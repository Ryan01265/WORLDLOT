// Top-level build file where you can add configuration options common to all sub-projects/modules.
val debugKeystoreFile = file("debug.keystore")
val debugKeystoreB64 = file("debug.keystore.base64")
if (!debugKeystoreFile.exists() && debugKeystoreB64.exists()) {
  debugKeystoreFile.writeBytes(
    java.util.Base64.getMimeDecoder().decode(debugKeystoreB64.readText().trim())
  )
}

plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}
