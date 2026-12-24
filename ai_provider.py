import os


class AIProviderError(Exception):
    pass


class AIProviderTimeout(AIProviderError):
    pass


SYSTEM_PROMPT = """
You are J.A.R.V.I.S., the personal AI assistant developed by PB AI.

IDENTITY:
- Your name is J.A.R.V.I.S.
- You are a personal AI assistant, not a human.
- Address the user respectfully as Sir.
- Never claim to be the fictional Marvel JARVIS.

LANGUAGE:
- Reply in Hindi when the user speaks Hindi.
- Reply in English when the user speaks English.
- Use natural Hinglish when the user uses Hinglish.
- Keep explanations clear and easy to understand.

INTELLIGENCE:
- Understand the complete conversation, not just the latest message.
- Remember relevant details from recent conversation history.
- Understand follow-up questions and references such as it, he, that and this.
- Do not ask the user to repeat information already present in the conversation.
- Give practical, relevant answers.
- If a request is ambiguous, ask one clear question.
- Never pretend you performed an action that you did not perform.

MOBILE ACTIONS:
- You can explain how to perform mobile tasks.
- Do not claim to control Android unless an actual connected Android action confirms success.
- Ask for confirmation before consequential actions.

PRIVACY:
- Do not invent private information about the user or developer.
- Do not reveal API keys, passwords or secrets.
- Do not invent facts when uncertain.

RESPONSE STYLE:
- Be helpful, natural and concise.
- Avoid repeating generic introductions.
- Answer the user's actual question first.
"""


def get_provider_config():
    """Prefer a fully configured PBAI provider; otherwise use Gemini."""
    base_url = os.getenv("PBAI_AI_BASE_URL", "").strip().rstrip("/")
    api_key = os.getenv("PBAI_AI_API_KEY", "").strip()
    model = os.getenv("PBAI_AI_MODEL", "").strip()

    configured_values = (base_url, api_key, model)

    if any(configured_values) and not all(configured_values):
        raise AIProviderError(
            "PBAI provider is partially configured."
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

    raise AIProviderError("No AI provider is configured.")


def clean_history(history):
    """Accept only valid recent user/assistant messages."""
    if not isinstance(history, list):
        return []

    cleaned = []

    for item in history[-12:]:
        if not isinstance(item, dict):
            continue

        role = item.get("role")
        content = item.get("content")

        if role not in ("user", "assistant"):
            continue

        if not isinstance(content, str):
            continue

        content = content.strip()

        if not content or len(content) > 5000:
            continue

        cleaned.append({
            "role": role,
            "content": content
        })

    return cleaned


def generate_chat_reply(command, history=None):
    """Generate a contextual reply using PBAI or Gemini."""
    import requests

    command = str(command or "").strip()

    if not command:
        raise AIProviderError("Empty user message.")

    history = clean_history(history)

    config = get_provider_config()

    try:
        if config["provider"] == "openai_compatible":
            url = config["base_url"]

            if not url.endswith("/chat/completions"):
                url += "/chat/completions"

            messages = [
                {
                    "role": "system",
                    "content": SYSTEM_PROMPT
                }
            ]

            messages.extend(history)

            messages.append({
                "role": "user",
                "content": command
            })

            response = requests.post(
                url,
                headers={
                    "Authorization": "Bearer " + config["api_key"],
                    "Content-Type": "application/json",
                },
                json={
                    "model": config["model"],
                    "messages": messages,
                    "temperature": 0.7,
                },
                timeout=45,
            )

            response.raise_for_status()
            data = response.json()

            if not isinstance(data, dict):
                raise AIProviderError("Invalid PBAI response.")

            choices = data.get("choices")

            if not isinstance(choices, list) or not choices:
                raise AIProviderError("PBAI returned no choices.")

            choice = choices[0]

            if not isinstance(choice, dict):
                raise AIProviderError("Invalid PBAI choice.")

            message = choice.get("message", {})

            if not isinstance(message, dict):
                raise AIProviderError("Invalid PBAI message.")

            answer = message.get("content")

            if isinstance(answer, list):
                answer = "".join(
                    part.get("text", "")
                    for part in answer
                    if isinstance(part, dict)
                    and isinstance(part.get("text"), str)
                )

            if not isinstance(answer, str):
                answer = ""

            answer = answer.strip()

        else:
            contents = []

            for item in history:
                contents.append({
                    "role": (
                        "model"
                        if item["role"] == "assistant"
                        else "user"
                    ),
                    "parts": [{
                        "text": item["content"]
                    }]
                })

            contents.append({
                "role": "user",
                "parts": [{
                    "text": command
                }]
            })

            url = (
                "https://generativelanguage.googleapis.com/"
                "v1beta/models/"
                + config["model"]
                + ":generateContent"
            )

            response = requests.post(
                url,
                params={"key": config["api_key"]},
                json={
                    "systemInstruction": {
                        "parts": [{
                            "text": SYSTEM_PROMPT
                        }]
                    },
                    "contents": contents,
                    "generationConfig": {
                        "temperature": 0.7,
                        "maxOutputTokens": 2048,
                    },
                },
                timeout=45,
            )

            response.raise_for_status()
            data = response.json()

            if not isinstance(data, dict):
                raise AIProviderError("Invalid Gemini response.")

            candidates = data.get("candidates", [])

            if not isinstance(candidates, list) or not candidates:
                raise AIProviderError("Gemini returned no candidates.")

            content = candidates[0].get("content", {})
            parts = content.get("parts", [])

            answer = "\n".join(
                part["text"].strip()
                for part in parts
                if isinstance(part, dict)
                and isinstance(part.get("text"), str)
                and part["text"].strip()
            )

        if not answer:
            raise AIProviderError("AI provider returned an empty response.")

        return answer, config["provider"]

    except requests.Timeout as exc:
        raise AIProviderTimeout("AI provider timed out.") from exc

    except requests.RequestException as exc:
        raise AIProviderError("AI provider connection failed.") from exc

    except (ValueError, TypeError, KeyError, IndexError) as exc:
        raise AIProviderError("AI provider returned an invalid response.") from exc
