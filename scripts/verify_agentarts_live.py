"""Verify an already deployed backend -> AgentArts call; never accepts fallback."""
import argparse
import json
import os
import urllib.request
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--backend', default='http://127.0.0.1:8001')
    parser.add_argument('--manual-id', required=True)
    parser.add_argument('--query', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    headers = {'Content-Type': 'application/json'}
    if os.environ.get('TECHROUTE_ACCESS_TOKEN'):
        headers['Authorization'] = 'Bearer '+os.environ['TECHROUTE_ACCESS_TOKEN']
    request = urllib.request.Request(args.backend.rstrip('/')+'/v2/manual/rag/query',
        data=json.dumps({'manual_id': args.manual_id, 'query': args.query}).encode(),
        headers=headers)
    with urllib.request.urlopen(request, timeout=65) as response:
        envelope = json.load(response)
    data = envelope.get('data', {})
    if not envelope.get('success') or data.get('provider') != 'agentarts' or not data.get('execution_id'):
        raise SystemExit('NOT VERIFIED: no successful AgentArts execution receipt; local answers do not qualify.')
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding='utf-8')
    print('Verified AgentArts execution:', data['execution_id'])


if __name__ == '__main__':
    main()
