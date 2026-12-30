// Solo para CI: a veces Maven Central corta a los servidores de GitHub por exceso de peticiones. Esta es su copia oficial en Google.
allprojects { tasks.withType<Test>().configureEach { systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2") } }
fun RepositoryHandler.mirror() = all {
    if (this is MavenArtifactRepository && url.toString().contains("repo.maven.apache.org")) setUrl("https://maven-central.storage-download.googleapis.com/maven2/")
}
beforeSettings {
    pluginManagement.repositories.mirror()
    dependencyResolutionManagement.repositories.mirror()
}
