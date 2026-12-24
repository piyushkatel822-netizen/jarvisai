import unittest
from unittest.mock import patch

import server
from ai_provider import AIProviderError, AIProviderTimeout


class AskEndpointTests(unittest.TestCase):

    def setUp(self):
        server.app.config["TESTING"] = True
        self.client = server.app.test_client()

    @patch.object(server, "generate_chat_reply")
    def test_ask_forwards_conversation_history(self, mock_ai):
        mock_ai.return_value = ("I remember your project.", "openai_compatible")

        history = [
            {"role": "user", "content": "What is my project?"},
            {"role": "assistant", "content": "PB AI."}
        ]

        response = self.client.post("/ask", json={
            "command": "Tell me more",
            "history": history
        })

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.get_json()["reply"], "I remember your project.")
        mock_ai.assert_called_once_with(
            "Tell me more",
            history=history
        )

    @patch.object(server, "generate_chat_reply")
    def test_greeting_uses_local_reply(self, mock_ai):
        response = self.client.post("/ask", json={"command": "hello"})

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.get_json()["source"], "local_jarvis")
        mock_ai.assert_not_called()

    @patch.object(server, "generate_chat_reply")
    def test_empty_command_returns_400(self, mock_ai):
        response = self.client.post("/ask", json={"command": "  "})

        self.assertEqual(response.status_code, 400)
        mock_ai.assert_not_called()


    @patch.object(server, "generate_chat_reply")
    def test_provider_timeout_returns_504(self, mock_ai):
        mock_ai.side_effect = AIProviderTimeout("Timed out")

        response = self.client.post("/ask", json={
            "command": "Explain artificial intelligence"
        })

        self.assertEqual(response.status_code, 504)
        self.assertIn("reply", response.get_json())

    @patch.object(server, "generate_chat_reply")
    def test_provider_error_returns_502(self, mock_ai):
        mock_ai.side_effect = AIProviderError("Provider unavailable")

        response = self.client.post("/ask", json={
            "command": "Explain artificial intelligence"
        })

        self.assertEqual(response.status_code, 502)
        self.assertIn("reply", response.get_json())


if __name__ == "__main__":
    unittest.main()
