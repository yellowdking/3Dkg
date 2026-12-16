import java.util.Properties

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "3Dkg"
include(":core")

val skipAndroidApp = providers.gradleProperty("skipAndroidApp")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)

val localPropsFile = file("local.properties")
val hasLocalSdkDir = if (localPropsFile.isFile) {
    Properties().apply {
        localPropsFile.inputStream().use { load(it) }
    }.getProperty("sdk.dir")?.trim()?.isNotEmpty() == true
} else {
    false
}

val hasEnvAndroidSdk = !System.getenv("ANDROID_HOME").isNullOrBlank() ||
    !System.getenv("ANDROID_SDK_ROOT").isNullOrBlank()

if (!skipAndroidApp && (hasLocalSdkDir || hasEnvAndroidSdk)) {
    include(":app")
}
