import unittest
from verification_environment import verification_env


class VerificationEnvironmentTest(unittest.TestCase):
    def test_never_inherits_video_or_translation_credentials(self):
        original = {
            "JAVA_HOME": "jdk-test",
            "YOUTUBE_API_KEY": "manual-example",
            "GOCTIN_YOUTUBE_SYNC_ENABLED": "true",
            "goctin_youtube_oauth_client_secret": "example",
            "APP_YOUTUBE_API_KEY_FILE": "example",
            "GOCTIN_TRANSLATION_GOOGLE_API_KEY": "example",
            "APP_TRANSLATION_ENABLED": "true",
        }
        self.assertEqual(verification_env(original), {
            "JAVA_HOME": "jdk-test", "GOCTIN_YOUTUBE_SYNC_ENABLED": "false"
        })
        self.assertEqual(original["GOCTIN_YOUTUBE_SYNC_ENABLED"], "true")

    def test_defaults_to_no_provider(self):
        self.assertEqual(verification_env({}), {"GOCTIN_YOUTUBE_SYNC_ENABLED": "false"})
