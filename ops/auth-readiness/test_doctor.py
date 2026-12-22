import argparse
import unittest
from doctor import run

class ReadinessTest(unittest.TestCase):
    def fixture(self, google=False, other=False):
        cases = []
        def fetch(path, session=None, body=None):
            cases.append((path, session, body))
            if path == "/health":
                return {"service":"Altronics Voice", "google":google}
            if path == "/providers":
                return {"providers":{"cloudflare":"cloud-model","openai":"gpt-model" if other else None}}
            return {"results":[{"provider":body["providers"][0],"answer":"hello"}]}
        return cases, fetch

    def exercise(self, fetch, check=False, provider=None, key="a"*64):
        outputs = []
        args = argparse.Namespace(check_providers=check, live_provider=provider)
        status = run(args, fetch=fetch, prompt=lambda _: key, out=outputs.append)
        self.assertNotIn(key,"\n".join(outputs))
        return status, outputs

    def test_default_does_not_call_model(self):
        calls,fetch=self.fixture()
        status,out=self.exercise(fetch)
        self.assertEqual(status,2)
        self.assertIn("not configured",out[0])
        self.assertEqual([x[0] for x in calls],["/health"])

    def test_availability_is_read_only(self):
        calls,fetch=self.fixture(google=True)
        status,out=self.exercise(fetch,check=True)
        self.assertEqual(status,0)
        self.assertIn("configured; physical login not verified",out[0])
        self.assertEqual([x[0] for x in calls],["/health","/providers"])

    def test_unconfigured_provider_never_spends(self):
        calls,fetch=self.fixture()
        status,_=self.exercise(fetch,provider="openai")
        self.assertEqual(status,2)
        self.assertEqual([x[0] for x in calls],["/health","/providers"])

    def test_live_requests_exactly_one_selected_provider(self):
        calls,fetch=self.fixture(other=True)
        status,out=self.exercise(fetch,provider="openai")
        self.assertEqual(status,0)
        self.assertEqual([x[0] for x in calls],["/health","/providers","/chat"])
        self.assertEqual(calls[-1][2]["providers"],["openai"])
        self.assertNotIn("hello", "\n".join(out))

    def test_invalid_session_never_leaves_terminal(self):
        calls,fetch=self.fixture()
        with self.assertRaises(ValueError):
            self.exercise(fetch,check=True,key="bad")
        self.assertEqual(len(calls),1)

if __name__ == "__main__":
    unittest.main()
