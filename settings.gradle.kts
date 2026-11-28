pluginManagement {
    repositories {
        google()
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

rootProject.name = "CvCard"
// :app           - CV business card (Vizitinė kortelė)
// :foxcam        - camera + photo editor app (FoxCam)
// :photostudio   - camera, editor, fox face filter and photo history, used by both apps
// :designsystem  - shared space-fox theme
include(":app", ":foxcam", ":photostudio", ":designsystem")
