pluginManagement {
    val useAliyun = System.getenv("CI").isNullOrEmpty()
    repositories {
        if (useAliyun) {
            maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin/") }
            maven { url = uri("https://maven.aliyun.com/repository/google/") }
            maven { url = uri("https://maven.aliyun.com/repository/public/") }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    val useAliyun = System.getenv("CI").isNullOrEmpty()
    repositories {
        if (useAliyun) {
            maven { url = uri("https://maven.aliyun.com/repository/google/") }
            maven { url = uri("https://maven.aliyun.com/repository/public/") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "MotionHub"


include(":app")
include(":annotation-scanner")
