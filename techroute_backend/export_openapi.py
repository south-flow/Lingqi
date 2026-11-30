"""Export FastAPI OpenAPI schema to a versioned contract file."""

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from techroute_backend.server import app


def main() -> None:
    out_path = ROOT / "contracts" / "techroute-openapi.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    schema = app.openapi()
    out_path.write_text(json.dumps(schema, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"OpenAPI exported to: {out_path}")


if __name__ == "__main__":
    main()
