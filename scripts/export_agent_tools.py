"""Export only the three REST tools for AgentArts OpenAPI 3.0 import."""
import argparse
import json
from pathlib import Path
from urllib.parse import urlsplit
from techroute_backend.server import app


def convert(value):
    if isinstance(value, list):
        return [convert(item) for item in value]
    if not isinstance(value, dict):
        return value
    result = {key: convert(item) for key, item in value.items()}
    variants = result.get('anyOf', [])
    if any(v.get('type') == 'null' for v in variants):
        non_null = [v for v in variants if v.get('type') != 'null']
        result.pop('anyOf')
        result.update(non_null[0] if len(non_null) == 1 else {'anyOf': non_null})
        result['nullable'] = True
    return result


def build_contract(base):
    spec = convert(app.openapi())
    spec['openapi'] = '3.0.3'
    spec['info'] = {'title': 'Lingqi AgentArts Tools', 'version': '1.0.0'}
    spec['servers'] = [{'url': base}]
    spec['paths'] = {p: v for p, v in spec['paths'].items() if p.startswith('/v2/agent/tools/')}
    spec['components']['securitySchemes'] = {'ToolKey': {'type': 'apiKey', 'in': 'header', 'name': 'X-Tool-Key'}}
    spec['security'] = [{'ToolKey': []}]
    for methods in spec['paths'].values():
        for operation in methods.values():
            operation['parameters'] = [p for p in operation.get('parameters', []) if p['name'].lower() != 'x-tool-key']
    return spec


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--base-url', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    url = urlsplit(args.base_url)
    if url.scheme != 'https' or not url.hostname or url.username or url.password or url.query or url.fragment:
        raise SystemExit('Use your actual reachable HTTPS backend origin; do not put credentials in the URL.')
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(build_contract(args.base_url.rstrip('/')), ensure_ascii=False, indent=2), encoding='utf-8')
