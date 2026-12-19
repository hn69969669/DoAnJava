import importlib.util
import json
from pathlib import Path
import sys
import tempfile
import threading
import unittest
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import urlopen

source = Path(__file__).resolve().parents[2] / 'cong-cu' / 'youtube_oauth_local.py'
spec = importlib.util.spec_from_file_location('youtube_oauth_local', source)
oauth = importlib.util.module_from_spec(spec)
spec.loader.exec_module(oauth)


class OAuthLocalTest(unittest.TestCase):
    def test_callback_rejects_bad_state_and_uses_pkce_and_readonly(self):
        observed = []
        def fake_browser(url):
            params = parse_qs(urlsplit(url).query)
            observed.append(params)
            redirect = params['redirect_uri'][0]
            def simulate():
                try:
                    urlopen(redirect + '?state=incorrect&code=injected', timeout=3).close()
                except HTTPError as e:
                    observed.append(e.code)
                    e.close()
                urlopen(redirect + '?' + urlencode({'state': 'right', 'code': 'stub'}), timeout=3).close()
            threading.Thread(target=simulate, daemon=True).start()
            return True
        code, redirect = oauth.get_code('client', 'verifier', 'right', fake_browser, timeout=5)
        self.assertEqual(code, 'stub')
        self.assertEqual(observed[1], 400)
        self.assertEqual(urlsplit(redirect).hostname, '127.0.0.1')
        self.assertEqual(observed[0]['code_challenge_method'], ['S256'])
        self.assertEqual(observed[0]['scope'], [oauth.SCOPE])
        self.assertEqual(observed[0]['access_type'], ['offline'])

    def test_requires_desktop_client_json(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / 'client.json'
            path.write_text(json.dumps({'web': {}}), encoding='utf8')
            with self.assertRaises(ValueError):
                oauth.get_client(path)
            path.write_text(json.dumps({'installed': {
                'client_id': 'abc.apps.googleusercontent.com', 'client_secret': 'example'}}), encoding='utf8')
            self.assertEqual(oauth.get_client(path), ('abc.apps.googleusercontent.com', 'example'))

    @unittest.skipUnless(sys.platform == 'win32', 'DPAPI is Windows only')
    def test_vault_roundtrip_no_plaintext(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / 'oauth.dpapi'
            values = {'refresh_token': 'fixture-not-a-real-token'}
            oauth.store(path, values)
            self.assertNotIn(b'fixture-not-a-real-token', path.read_bytes())
            self.assertEqual(json.loads(oauth.dpapi(path.read_bytes(), decrypt=True)), values)

    def test_profile_rejects_escape(self):
        with self.assertRaises(oauth.argparse.ArgumentTypeError):
            oauth.validated_profile('../something')
