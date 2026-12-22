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
rootProject.name = "NaPlanner"
include(":app")

// The benchmark module is opt-in so default builds (CI, Android Studio
// sync) stay lean and never compile instrumentation code accidentally:
// run benchmarks with -PincludeBenchmarks=true (see PERFORMANCE.md).
if (providers.gradleProperty("includeBenchmarks").getOrElse("false").toBoolean()) {
    include(":benchmark")
}
