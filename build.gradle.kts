import java.io.File
import java.util.Base64
import java.util.Locale
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

/**
 * Ensures debug.keystore exists before debug signing validation without modifying existing keystores
 * or signingConfigs. Prefers decoding debug.keystore.base64 to keep signing identity identical,
 * and falls back to keytool if the base64 file is absent.
 */
abstract class EnsureDebugKeystoreTask : DefaultTask() {
  @get:Internal
  abstract val keystoreFile: RegularFileProperty

  @get:Internal
  abstract val base64File: RegularFileProperty

  init {
    group = "signing"
    description = "Restores or generates debug.keystore only if it is missing."
    doNotTrackState("Only creates debug.keystore when missing; preserves existing keystores.")
  }

  @TaskAction
  fun ensureKeystore() {
    val target = keystoreFile.get().asFile
    if (target.exists() && target.length() > 0L) {
      return
    }
    target.parentFile?.mkdirs()

    val encodedSource = base64File.get().asFile
    if (encodedSource.exists() && encodedSource.length() > 0L) {
      val cleaned = encodedSource.readText(Charsets.UTF_8).trim()
      val decoded = Base64.getMimeDecoder().decode(cleaned)
      target.writeBytes(decoded)
      logger.lifecycle("Restored missing debug.keystore from debug.keystore.base64")
      return
    }

    val isWindows = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")
    val bundledKeytool = File(
      System.getProperty("java.home"),
      if (isWindows) "bin/keytool.exe" else "bin/keytool"
    )
    val keytoolExecutable = if (bundledKeytool.exists()) bundledKeytool.absolutePath else "keytool"

    val process = ProcessBuilder(
      keytoolExecutable,
      "-genkeypair",
      "-noprompt",
      "-keystore", target.absolutePath,
      "-storetype", "PKCS12",
      "-storepass", "android",
      "-keypass", "android",
      "-alias", "androiddebugkey",
      "-keyalg", "RSA",
      "-keysize", "2048",
      "-validity", "10000",
      "-dname", "CN=Android Debug,O=Android,C=US"
    ).redirectErrorStream(true).start()

    val output = process.inputStream.bufferedReader().readText()
    val exitCode = process.waitFor()
    if (exitCode != 0 || !target.exists()) {
      error("Failed to generate debug.keystore via keytool (exit $exitCode): $output")
    }
    logger.lifecycle("Generated missing debug.keystore via keytool")
  }
}

val ensureDebugKeystore = tasks.register<EnsureDebugKeystoreTask>("ensureDebugKeystore") {
  keystoreFile.set(layout.projectDirectory.file("debug.keystore"))
  base64File.set(layout.projectDirectory.file("debug.keystore.base64"))
}

subprojects {
  tasks.matching { it.name == "validateSigningDebug" }.configureEach {
    dependsOn(ensureDebugKeystore)
  }
}
