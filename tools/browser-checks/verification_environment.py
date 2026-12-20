"""Environment boundary for opt-in browser diagnostics."""
def verification_env(env):
    result = {
        name: value for name, value in env.items()
        if name.upper() != "YOUTUBE_API_KEY" and not name.upper().startswith((
            "GOCTIN_YOUTUBE_", "GOCTIN_TRANSLATION_", "APP_TRANSLATION_", "APP_YOUTUBE_"
        ))
    }
    result["GOCTIN_YOUTUBE_SYNC_ENABLED"] = "false"
    return result
