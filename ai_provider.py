import os


class AIProviderError(Exception):
    pass


class AIProviderTimeout(AIProviderError):
    pass


def get_provider_config():
    """Prefer a fully configured PBAI provider; otherwise use Gemini."""
    base_url = os.getenv("PBAI_AI_BASE_URL", "").strip().rstrip("/")
    api_key = os.getenv("PBAI_AI_API_KEY", "").strip()
    model = os.getenv("PBAI_AI_MODEL", "").strip()

    configured_values = (base_url, api_key, model)
    if any(configured_values) and not all(configured_values):
        raise AIProviderError(
            "PBAI provider is partially configured. Set BASE_URL, API_KEY and MODEL."
        )

    if base_url and api_key and model:
        return {
            "provider": "openai_compatible",
            "base_url": base_url,
            "api_key": api_key,
            "model": model,
        }

    gemini_key = os.getenv("GEMINI_API_KEY", "").strip()
    if gemini_key:
        return {
            "provider": "gemini",
            "api_key": gemini_key,
            "model": "gemini-3.6-flash",
        }

    raise AIProviderError(
        "No AI provider is configured. Configure PBAI provider or Gemini."
    )


def generate_chat_reply(command):
    """Generate a chat reply using PBAI or the Gemini fallback."""
    import requests

    config = get_provider_config()

    try:
        if config["provider"] == "openai_compatible":
            url = config["base_url"]
            if not url.endswith("/chat/completions"):
                url += "/chat/completions"

            response = requests.post(
                url,
                headers={
                    "Authorization": "Bearer " + config["api_key"],
                    "Content-Type": "application/json",
                },
                json={
                    "model": config["model"],
                    "messages": [
                        {
                            "role": "system",
                            "content": (
                                "You are PB AI JARVIS, a helpful AI assistant. "
                                "Reply clearly and briefly. Use Hinglish when "
                                "appropriate. Do not invent private information."
                            ),
                        },
                        {"role": "user", "content": command},
                    ],
                },
                timeout=45,
            )
            response.raise_for_status()
            data = response.json()
            if not isinstance(data, dict):
                raise AIProviderError("PBAI provider returned an invalid response.")

            choices = data.get("choices")
            if not isinstance(choices, list) or not choices:
                raise AIProviderError("PBAI provider returned no choices.")

            choice = choices[0]
            if not isinstance(choice, dict):
                raise AIProviderError("PBAI provider returned an invalid choice.")

            message = choice.get("message", {})
            if not isinstance(message, dict):
                raise AIProviderError("PBAI provider returned an invalid message.")

            answer = message.get("content")

            if isinstance(answer, str):
                answer = answer.strip()
            elif isinstance(answer, list):
                text_parts = []
                for part in answer:
                    if isinstance(part, dict):
                        part_text = part.get("text")
                        if isinstance(part_text, str):
                            text_parts.append(part_text)
                answer = "".join(text_parts).strip()
            else:
                answer = ""

        else:
            url = (
                "https://generativelanguage.googleapis.com/"
                "v1beta/models/gemini-3.6-flash:generateContent"
            )
            prompt = (
                "You are PB AI — JARVIS, a helpful AI assistant. "
                "Reply briefly and clearly in Hinglish when appropriate. "
                "Do not claim Tony Stark is your real-world creator. "
                "Do not invent private information about the developer. "
                "User: " + command
            )
            response = requests.post(
                url,
                params={"key": config["api_key"]},
                json={
                    "contents": [{
                        "parts": [{"text": prompt}]
                    }]
                },
                timeout=30,
            )
            response.raise_for_status()
            data = response.json()
            if not isinstance(data, dict):
                raise AIProviderError("Gemini returned an invalid response.")

            candidates = data.get("candidates", [])
            if not isinstance(candidates, list):
                raise AIProviderError("Gemini returned invalid candidates.")

            parts = []
            if candidates:
                candidate = candidates[0]
                if not isinstance(candidate, dict):
                    raise AIProviderError("Gemini returned an invalid candidate.")

                content = candidate.get("content", {})
                if not isinstance(content, dict):
                    raise AIProviderError("Gemini returned invalid content.")

                parts = content.get("parts", [])
                if not isinstance(parts, list):
                    raise AIProviderError("Gemini returned invalid parts.")

            text_parts = []
            for part in parts:
                if not isinstance(part, dict):
                    raise AIProviderError("Gemini returned an invalid text part.")
                part_text = part.get("text")
                if isinstance(part_text, str) and part_text.strip():
                    text_parts.append(part_text.strip())

            answer = "\n".join(text_parts).strip()

        if not answer:
            raise AIProviderError("AI provider returned an empty response.")

        return answer, config["provider"]

    except requests.Timeout as exc:
        raise AIProviderTimeout("AI provider timed out.") from exc
    except requests.RequestException as exc:
        raise AIProviderError("AI provider connection failed.") from exc
    except (ValueError, TypeError, KeyError, IndexError) as exc:
        raise AIProviderError("AI provider returned an invalid response.") from exc
