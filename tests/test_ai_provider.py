import os
import unittest
from unittest.mock import patch

from ai_provider import (get_provider_config, generate_chat_reply, AIProviderError, AIProviderTimeout)


class ProviderConfigTests(unittest.TestCase):

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "PBAI_AI_MODEL": "test-model",
        "GEMINI_API_KEY": "gemini-test-key",
    }, clear=True)
    def test_prefers_complete_pbai_configuration(self):
        config = get_provider_config()
        self.assertEqual(config["provider"], "openai_compatible")
        self.assertEqual(config["model"], "test-model")

    @patch.dict(os.environ, {
        "GEMINI_API_KEY": "gemini-test-key",
    }, clear=True)
    def test_uses_gemini_fallback(self):
        config = get_provider_config()
        self.assertEqual(config["provider"], "gemini")

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "GEMINI_API_KEY": "gemini-test-key",
    }, clear=True)
    def test_partial_pbai_configuration_raises_error(self):
        with self.assertRaises(AIProviderError):
            get_provider_config()

    @patch.dict(os.environ, {}, clear=True)
    def test_missing_configuration_raises_error(self):
        with self.assertRaises(AIProviderError):
            get_provider_config()


class FakeResponse:
    def __init__(self, data):
        self.data = data

    def raise_for_status(self):
        pass

    def json(self):
        return self.data


class ProviderRequestTests(unittest.TestCase):

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "PBAI_AI_MODEL": "test-model",
    }, clear=True)
    @patch("requests.post")
    def test_pbai_success(self, post):
        post.return_value = FakeResponse({
            "choices": [{"message": {"content": "Hello from PBAI"}}]
        })

        reply, provider = generate_chat_reply("Hello")

        self.assertEqual(reply, "Hello from PBAI")
        self.assertEqual(provider, "openai_compatible")
        self.assertIn("/chat/completions", post.call_args.args[0])

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "PBAI_AI_MODEL": "test-model",
    }, clear=True)
    @patch("requests.post")
    def test_pbai_rejects_null_and_empty_content(self, post):
        for content in (None, "", [], 123):
            with self.subTest(content=content):
                post.return_value = FakeResponse({
                    "choices": [{"message": {"content": content}}]
                })
                with self.assertRaises(AIProviderError):
                    generate_chat_reply("Hello")

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "PBAI_AI_MODEL": "test-model",
    }, clear=True)
    @patch("requests.post")
    def test_pbai_rejects_malformed_response_structure(self, post):
        malformed = [
            [],
            {"choices": {}},
            {"choices": ["invalid-choice"]},
        ]

        for payload in malformed:
            with self.subTest(payload=payload):
                post.return_value = FakeResponse(payload)
                with self.assertRaises(AIProviderError):
                    generate_chat_reply("Hello")

    @patch.dict(os.environ, {
        "GEMINI_API_KEY": "test-gemini-key",
    }, clear=True)
    @patch("requests.post")
    def test_gemini_success(self, post):
        post.return_value = FakeResponse({
            "candidates": [{
                "content": {
                    "parts": [
                        {"text": "Hello"},
                        {"text": "from Gemini"}
                    ]
                }
            }]
        })

        reply, provider = generate_chat_reply("Hello")

        self.assertEqual(reply, "Hello\nfrom Gemini")
        self.assertEqual(provider, "gemini")

    @patch.dict(os.environ, {
        "GEMINI_API_KEY": "test-gemini-key",
    }, clear=True)
    @patch("requests.post")
    def test_provider_timeout(self, post):
        import requests
        post.side_effect = requests.Timeout("simulated timeout")

        with self.assertRaises(AIProviderTimeout):
            generate_chat_reply("Hello")

    @patch.dict(os.environ, {
        "GEMINI_API_KEY": "test-gemini-key",
    }, clear=True)
    @patch("requests.post")
    def test_empty_response_raises_error(self, post):
        post.return_value = FakeResponse({"candidates": []})

        with self.assertRaises(AIProviderError):
            generate_chat_reply("Hello")



class ConversationHistoryTests(unittest.TestCase):

    @patch.dict(os.environ, {
        "PBAI_AI_BASE_URL": "https://example.invalid/v1",
        "PBAI_AI_API_KEY": "test-key",
        "PBAI_AI_MODEL": "test-model",
    }, clear=True)
    @patch("requests.post")
    def test_pbai_receives_conversation_history(self, post):
        post.return_value = FakeResponse({
            "choices": [{"message": {"content": "Your project is PB AI."}}]
        })

        history = [
            {"role": "user", "content": "What is my project?"},
            {"role": "assistant", "content": "Your project is PB AI."}
        ]

        generate_chat_reply("Tell me more", history=history)

        payload = post.call_args.kwargs["json"]
        messages = payload["messages"]

        self.assertEqual(messages[0]["role"], "system")
        self.assertEqual(messages[1]["content"], "What is my project?")
        self.assertEqual(messages[2]["content"], "Your project is PB AI.")
        self.assertEqual(messages[3]["content"], "Tell me more")

    @patch.dict(os.environ, {
        "GEMINI_API_KEY": "test-gemini-key",
    }, clear=True)
    @patch("requests.post")
    def test_gemini_receives_conversation_history(self, post):
        post.return_value = FakeResponse({
            "candidates": [{
                "content": {
                    "parts": [{"text": "Your project is PB AI."}]
                }
            }]
        })

        history = [
            {"role": "user", "content": "What is my project?"},
            {"role": "assistant", "content": "Your project is PB AI."}
        ]

        generate_chat_reply("Tell me more", history=history)

        payload = post.call_args.kwargs["json"]
        contents = payload["contents"]

        self.assertEqual(contents[0]["role"], "user")
        self.assertEqual(contents[0]["parts"][0]["text"], "What is my project?")
        self.assertEqual(contents[1]["role"], "model")
        self.assertEqual(contents[1]["parts"][0]["text"], "Your project is PB AI.")
        self.assertEqual(contents[2]["parts"][0]["text"], "Tell me more")
        self.assertIn("systemInstruction", payload)



if __name__ == "__main__":
    unittest.main()
