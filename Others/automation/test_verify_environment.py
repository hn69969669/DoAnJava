"""The verifier must not inherit personal YouTube connectivity."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import verify


class VerificationEnvironmentTest(unittest.TestCase):
    ENV = {
        "YOUTUBE_API_KEY": "example-manual-key",
        "GOCTIN_YOUTUBE_SYNC_ENABLED": "true",
        "GOCTIN_YOUTUBE_OAUTH_CLIENT_ID": "example-client",
        "goctin_youtube_oauth_client_secret": "example-secret",
        "GOCTIN_YOUTUBE_OAUTH_REFRESH_TOKEN": "example-token",
        "JAVA_HOME": "jdk-test",
    }

    def test_cli_does_not_pass_credentials_to_maven_or_smoke(self):
        with (patch("sys.argv", ["verify.py", "--offline"]),
              patch.object(verify, "find_tools", return_value=("java", ["mvn"], self.ENV)),
              patch.object(verify, "check_wrapper", create=True),
              patch.object(verify.subprocess, "run") as run,
              patch.object(verify, "demo_smoke") as smoke):
            verify.main()
        expected = {"JAVA_HOME": "jdk-test", "GOCTIN_YOUTUBE_SYNC_ENABLED": "false"}
        self.assertEqual(run.call_args.kwargs["env"], expected)
        self.assertEqual(smoke.call_args.args[1], expected)
        self.assertEqual(self.ENV["GOCTIN_YOUTUBE_SYNC_ENABLED"], "true")

    def test_jar_launch_defaults_to_no_keys_and_has_one_manual_opt_in(self):
        for profile, explicit, has_key in (("default", False, False), ("default", True, True),
                                           ("demo", True, False)):
            with self.subTest(profile=profile, explicit=explicit):
                with (tempfile.TemporaryDirectory() as directory,
                      patch.object(verify.subprocess, "Popen", side_effect=ValueError("stop launch")) as launch):
                    with self.assertRaisesRegex(ValueError, "stop launch"):
                        with verify.running_jar("java", self.ENV, Path(directory), profile,
                                                allow_youtube_key=explicit):
                            self.fail("Must not launch any actual process")
                child = launch.call_args.kwargs["env"]
                expected = {"JAVA_HOME": "jdk-test", "GOCTIN_YOUTUBE_SYNC_ENABLED": "false"}
                if has_key:
                    expected["YOUTUBE_API_KEY"] = self.ENV["YOUTUBE_API_KEY"]
                self.assertEqual(child, expected)
                self.assertIn("--GOCTIN_YOUTUBE_SYNC_ENABLED=false", launch.call_args.args[0])
