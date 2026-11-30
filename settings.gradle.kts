pluginManagement {
    repositories {
        maven {url = uri("https://maven.aliyun.com/repository/central")}
        maven {url = uri("https://maven.aliyun.com/repository/public")}
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/releases") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven {url = uri("https://repo.huaweicloud.com/repository/maven")}
        maven {url = uri("https://repo.maven.apache.org/maven2/")}
        maven {url = uri("https://repo1.maven.org/maven2/")}
        maven {url = uri("https://www.jitpack.io") }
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
        maven {url = uri("https://maven.aliyun.com/repository/central")}
        maven {url = uri("https://maven.aliyun.com/repository/public")}
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/releases") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven {url = uri("https://repo.huaweicloud.com/repository/maven")}
        maven {url = uri("https://repo.maven.apache.org/maven2/")}
        maven {url = uri("https://repo1.maven.org/maven2/")}
        maven {url = uri("https://www.jitpack.io") }
        google()
        mavenCentral()
    }
}

rootProject.name = "profile001"
include(":app")
