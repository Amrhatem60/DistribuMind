import argparse
import importlib.metadata
import os
import re
import sys
from pathlib import Path


BASE_DIR = Path(__file__).resolve().parent
ENV_FILE = BASE_DIR / ".env"
REQUIREMENTS_FILE = BASE_DIR / "requirements.txt"

DEFAULTS = {
    "APP_NAME": "DistribuMind AI Service",
    "APP_VERSION": "1.0.0",
    "ENVIRONMENT": "development",
    "DEBUG": "false",
    "ANTHROPIC_API_KEY": "",
    "ANTHROPIC_MODEL": "",
    "AI_MOCK_MODE": "true",
    "AI_REQUEST_TIMEOUT_SECONDS": "30",
    "AI_MAX_OUTPUT_TOKENS": "1200",
    "AI_MAX_RESPONSE_CHARS": "12000",
    "AI_SERVICE_TOKEN": "",
}


def read_env_file(path):
    values = {}
    if not path.is_file():
        return values
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        name, value = line.split("=", 1)
        name = name.strip()
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in {'"', "'"}:
            value = value[1:-1]
        values[name] = value
    return values


def effective_config(env_file):
    file_values = read_env_file(env_file)
    config = dict(DEFAULTS)
    config.update({key: value for key, value in file_values.items() if value != ""})
    for name in DEFAULTS:
        if os.environ.get(name):
            config[name] = os.environ[name]
    return config


def parse_bool(name, value):
    normalized = value.strip().lower()
    if normalized not in {"true", "false"}:
        return None
    return normalized == "true"


def required_distributions(requirements_file):
    names = []
    if not requirements_file.is_file():
        return names
    for raw_line in requirements_file.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        name = re.split(r"[<>=!~;\\[]", line, maxsplit=1)[0].strip()
        if name:
            names.append(name)
    return names


def is_placeholder(name, value):
    normalized = value.strip().lower()
    if not normalized:
        return True
    placeholders = (
        "replace-with",
        "placeholder",
        "your_authorized_api_key",
        "your_account_model_id",
    )
    return any(marker in normalized for marker in placeholders)


def check_dependencies(requirements_file):
    missing = []
    for name in required_distributions(requirements_file):
        try:
            importlib.metadata.version(name)
        except importlib.metadata.PackageNotFoundError:
            missing.append(name)
    return missing


def run_preflight(env_file=ENV_FILE, requirements_file=REQUIREMENTS_FILE):
    problems = []
    warnings = []

    print(f"[OK] Python: {sys.version.split()[0]}")
    print("[OK] Interpreter: available")
    print(f"[INFO] Local configuration: {env_file}")
    print("[OK] Configuration secrets are never printed." if not env_file.is_file()
          else "[OK] Local configuration file detected.")

    missing = check_dependencies(requirements_file)
    if missing:
        problems.append(
            "Missing Python dependencies: " + ", ".join(missing)
            + ". Install them only inside AI-Service/.venv."
        )
    else:
        print("[OK] Required Python dependencies are installed.")

    config = effective_config(env_file)
    mock_mode = parse_bool("AI_MOCK_MODE", config["AI_MOCK_MODE"])
    environment = config["ENVIRONMENT"].strip().lower()

    if mock_mode is None:
        problems.append("AI_MOCK_MODE must be exactly true or false.")
        mock_mode = True

    if mock_mode:
        print("[OK] AI mode: mock. Offline academic demonstrations are supported.")
        if is_placeholder("AI_SERVICE_TOKEN", config["AI_SERVICE_TOKEN"]):
            if environment not in {"development", "test"}:
                problems.append("AI_SERVICE_TOKEN is required outside development/test.")
            else:
                warnings.append(
                    "AI_SERVICE_TOKEN is empty or a template placeholder. "
                    "It is optional only for development/test."
                )
    else:
        print("[OK] AI mode: real Anthropic provider.")
        if is_placeholder("ANTHROPIC_API_KEY", config["ANTHROPIC_API_KEY"]):
            problems.append("ANTHROPIC_API_KEY is missing in AI-Service/.env.")
        if is_placeholder("ANTHROPIC_MODEL", config["ANTHROPIC_MODEL"]):
            problems.append("ANTHROPIC_MODEL is missing in AI-Service/.env.")
        if is_placeholder("AI_SERVICE_TOKEN", config["AI_SERVICE_TOKEN"]):
            problems.append(
                "AI_SERVICE_TOKEN is missing. Set the same token in AI-Service/.env and Backend/.env."
            )

    numeric_limits = (
        ("AI_REQUEST_TIMEOUT_SECONDS", 1, 300),
        ("AI_MAX_OUTPUT_TOKENS", 1, 8192),
        ("AI_MAX_RESPONSE_CHARS", 1, 50000),
    )
    for name, minimum, maximum in numeric_limits:
        try:
            value = int(config[name])
            if value < minimum or value > maximum:
                problems.append(f"{name} must be between {minimum} and {maximum}.")
        except (TypeError, ValueError):
            problems.append(f"{name} must be an integer.")

    for warning in warnings:
        print(f"[WARN] {warning}")
    for problem in problems:
        print(f"[ERROR] {problem}")

    if missing:
        print(
            "[ACTION] From AI-Service: py -3 -m venv .venv && "
            ".venv\\Scripts\\python.exe -m pip install -r requirements.txt"
        )
    if problems:
        print(
            "[ACTION] Update only AI-Service/.env. "
            "Never add provider or service secrets to source control."
        )
        return 1

    print("[READY] AI configuration preflight passed.")
    return 0


def main():
    parser = argparse.ArgumentParser(description="Check DistribuMind AI local configuration.")
    parser.add_argument(
        "--env-file",
        type=Path,
        default=ENV_FILE,
        help="Configuration file to inspect (default: AI-Service/.env)",
    )
    parser.add_argument(
        "--requirements-file",
        type=Path,
        default=REQUIREMENTS_FILE,
        help="Requirements file used for dependency checks",
    )
    args = parser.parse_args()
    return run_preflight(args.env_file.resolve(), args.requirements_file.resolve())


if __name__ == "__main__":
    raise SystemExit(main())
