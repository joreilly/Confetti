import com.google.cloud.tools.jib.api.Containerizer
import com.google.cloud.tools.jib.api.DockerDaemonImage
import com.google.cloud.tools.jib.api.Jib
import com.google.cloud.tools.jib.api.RegistryImage
import com.google.cloud.tools.jib.api.buildplan.AbsoluteUnixPath
import com.google.cloud.tools.jib.api.buildplan.FileEntriesLayer
import gratatouille.tasks.GInputFile
import gratatouille.tasks.GInputFiles
import gratatouille.tasks.GTask
import java.io.File
import kotlin.io.path.name


@GTask
fun buildImage(
    jarFile: GInputFile,
    gcpServiceAccountJson: String?,
    runtimeClasspath: GInputFiles,
    imageName: String,
    mainClass: String,
    /** What the image starts from, built with the local Docker; null for a plain JDK. */
    dockerfile: GInputFile?,
) {
    val path = jarFile.toPath()
    // Skia comes with its library for every desktop platform: only this one is run.
    val jars = runtimeClasspath.map { it.file.toPath() }
        .filterNot { it.name.startsWith("skiko-awt-runtime-") && "linux-x64" !in it.name }
    // Numbered: two groups may each have a jar of the same name (Compose's runtime-desktop-<version>.jar).
    val classpath = jars.mapIndexed { i, jar -> jar to "classpath/$i-${jar.name}" }
    val imageRef: String
    val containerizer = if (gcpServiceAccountJson != null) {
        val repo = "${imageName}-images"
        imageRef = "$gcpRegion-docker.pkg.dev/$gcpProjectName/$repo/${imageName}"
        Containerizer.to(RegistryImage.named(imageRef).addCredential("_json_key", gcpServiceAccountJson))
    } else {
        imageRef = "confetti.${imageName}:latest"
        Containerizer.to(DockerDaemonImage.named(imageRef))
    }

    val base = dockerfile?.let { Jib.from(DockerDaemonImage.named(dockerBuild(it, "confetti.$imageName-base"))) }
        ?: Jib.from("azul/zulu-openjdk:25")

    base
        .addLayer(listOf(path), AbsoluteUnixPath.get("/"))
        .addFileEntriesLayer(
            FileEntriesLayer.builder().setName("classpath")
                .apply { classpath.forEach { (jar, to) -> addEntry(jar, AbsoluteUnixPath.get("/$to")) } }
                .build()
        )
        .setEntrypoint(
            "java",
            "-cp",
            (classpath.map { (_, to) -> to } + path.name).joinToString(":"),
            mainClass)
        .containerize(containerizer)

    println("Image deployed to '$imageRef'")
}

/** Builds [dockerfile] for Cloud Run's platform and returns [tag]. */
private fun dockerBuild(dockerfile: File, tag: String): String {
    val process = ProcessBuilder("docker", "build", "--platform", "linux/amd64", "-t", tag, "-f", dockerfile.path, dockerfile.parent)
        .inheritIO()
        .start()
    check(process.waitFor() == 0) { "docker build of $dockerfile failed" }
    return tag
}
