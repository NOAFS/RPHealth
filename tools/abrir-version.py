#!/usr/bin/env python3
"""Prueba en un teléfono virtual el APK que se va a publicar: abre, empieza una partida y la conserva al actualizar.

Uso: abrir-version.py <API de Android> <APK sin firmar>. Hace falta porque esa versión va recortada, y el recorte puede romper
lo que en la de pruebas funciona. Se instala una copia firmada con la clave pública de pruebas; el APK no se toca.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = "io.github.noafs.rphealth"
OUT = Path("build/telefono")
SDK = Path(os.environ["ANDROID_HOME"])
ADB = str(SDK / "platform-tools/adb")
READ = "uiautomator dump /sdcard/ui.xml 2>&1"


def adb(*args, seconds=120, check=True):
    return subprocess.run([ADB, *args], check=check, timeout=seconds, capture_output=True, text=True, errors="replace").stdout


def boot(api):
    avd = Path.home() / ".android/avd"
    avd.mkdir(parents=True, exist_ok=True)
    os.environ["ANDROID_AVD_HOME"] = str(avd)
    tools = SDK / "cmdline-tools/latest/bin"
    image = f"system-images;android-{api};default;x86_64"
    subprocess.run([tools / "sdkmanager", "emulator", "platform-tools", image], check=True, stdout=subprocess.DEVNULL)
    subprocess.run([tools / "avdmanager", "create", "avd", "--force", "--name", "telefono", "--package", image, "--device", "pixel_6"],
                   check=True, input="no\n", text=True)
    log = open(OUT / "emulador.txt", "w")
    subprocess.Popen([SDK / "emulator/emulator", "-avd", "telefono", "-no-window", "-no-audio", "-no-boot-anim", "-no-snapshot",
                      "-no-metrics", "-gpu", "swiftshader_indirect"], stdout=log, stderr=log)
    adb("wait-for-device", seconds=180)
    adb("shell", 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done', seconds=300)
    # Para poder detener el juego un momento al leer la pantalla: estas imágenes, sin tienda, lo permiten.
    # Recién arrancado, a veces corta la conexión en vez de contestar.
    for _ in range(5):
        adb("root", check=False)
        adb("wait-for-device")
        if adb("shell", "id", "-u", check=False).strip() == "0":
            break
        time.sleep(3)
    else:
        sys.exit("El teléfono no deja ser administrador")
    # Un teléfono lento avisa de que algo del sistema no responde, y ese aviso taparía el juego.
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")


def centre(node):
    left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
    return str((left + right) // 2), str((top + bottom) // 2)


def screen():
    nodes = dump()
    texts = {node.get("text", ""): node for node in nodes}
    # El aviso puede salir antes de poder apagarlo. Solo se quita el del sistema: si quien no responde es el juego, la prueba falla.
    if "System UI isn't responding" in texts and "Wait" in texts:
        print("El sistema del teléfono no respondía: se le da más tiempo", flush=True)
        adb("shell", "input", "tap", *centre(texts["Wait"]))
        return []
    return nodes


def dump():
    # Sin borrar la lectura anterior, si esta falla se tomaría por buena una pantalla que ya no está.
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    said = adb("shell", READ, check=False).strip()
    if "could not get idle state" in said:
        # Android solo lee una pantalla quieta, y en Android 9 el parpadeo del cursor o el combate cuentan como movimiento.
        # Con la lectura ya empezada, se detiene el juego lo justo para que la dé por quieta, y sigue a tiempo de responder con lo
        # que muestra. Detenido desde antes no vale: el juego tiene que enterarse de que alguien va a leer su pantalla.
        said = adb("shell", f"P=$(pidof {APP}); (sleep 3; kill -STOP $P; sleep 2; kill -CONT $P) & {READ}; wait", check=False).strip()
    text = adb("shell", "cat", "/sdcard/ui.xml", check=False)
    try:
        return list(ET.fromstring(text).iter("node"))
    except ET.ParseError:
        print(f"No se ha podido leer la pantalla: {said}", flush=True)
        return []


def find(text):
    """Espera a que se vea ese texto y dice dónde está. El que coincide entero va antes que el que solo lo contiene."""
    nodes = []
    for _ in range(20):
        nodes = screen()
        for match in (text.__eq__, lambda seen: text in seen):
            for node in nodes:
                if match(node.get("text", "")):
                    print(f"Se ve «{text}»", flush=True)
                    return centre(node)
        time.sleep(2)
    seen = sorted({node.get("text") for node in nodes if node.get("text")})
    sys.exit(f"No se ve «{text}». Lo que hay: {seen}")


def touch(text, then=None):
    """Toca ese texto. Con [then], lo repite mientras no se vea: un teléfono recién arrancado puede perder el primer toque."""
    for turn in range(3):
        adb("shell", "input", "tap", *find(text))
        time.sleep(2)
        if then is None:
            return
        for _ in range(5):
            seen = [node.get("text", "") for node in screen()]
            if any(then in words for words in seen):
                return
            time.sleep(2)
        print(f"Toque {turn + 1} en «{text}» sin efecto", flush=True)
    sys.exit(f"Tocar «{text}» no lleva a «{then}». Lo que hay: {sorted(set(filter(None, seen)))}")


def write(field, text):
    """Escribe en ese campo y comprueba que ha llegado: la primera vez que sale el teclado, lo escrito se puede perder."""
    for turn in range(3):
        touch(field)
        adb("shell", "input", "text", text)
        for _ in range(5):
            time.sleep(2)
            if any(text in node.get("text", "") for node in screen()):
                return
        print(f"Intento {turn + 1} de escribir «{text}» sin efecto", flush=True)
    sys.exit(f"No se puede escribir en «{field}»")


def start():
    print(adb("shell", "am", "start", "-W", "-n", f"{APP}/{APP}.MainActivity"), flush=True)


def main(api, unsigned):
    OUT.mkdir(parents=True, exist_ok=True)
    signer = max((SDK / "build-tools").iterdir(), key=lambda d: [int(n) for n in re.findall(r"\d+", d.name)]) / "apksigner"
    apk = str(OUT / "copia.apk")
    subprocess.run([signer, "sign", "--alignment-preserved", "--ks", "app/pruebas.keystore", "--ks-pass", "pass:android",
                    "--out", apk, unsigned], check=True)
    boot(api)
    try:
        adb("install", apk)
        start()
        touch("Español", then="Nombre")
        write("Nombre", "Maite")
        # Quita el teclado, que puede tapar el botón.
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)
        touch("Empezar", then="La Linde")
        adb("shell", "am", "force-stop", APP)
        adb("install", "-r", apk)
        start()
        find("La Linde")
        crashes = adb("logcat", "-d", "-b", "crash")
        if APP in crashes:
            sys.exit(f"Se ha cerrado sola:\n{crashes}")
    finally:
        (OUT / "registro.txt").write_text(adb("logcat", "-d", check=False))
        (OUT / "pantalla.png").write_bytes(subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout)
        adb("emu", "kill", check=False)


main(int(sys.argv[1]), sys.argv[2])
