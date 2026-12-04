"""Collect real local/cloud answers for review; refuses provider substitution.

Requires an explicitly supplied dataset and existing manual. May call billable
models, hence --allow-model-calls. Does not invent semantic accuracy scores.
"""
import argparse
import json
import math
import os
import time
import urllib.request
from pathlib import Path


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--backend', default='http://127.0.0.1:8001')
    parser.add_argument('--manual-id', required=True)
    parser.add_argument('--dataset', type=Path, required=True)
    parser.add_argument('--expected-provider', choices=['agentarts', 'local_agents', 'external_llm', 'local_retrieval'], required=True)
    parser.add_argument('--allow-model-calls', action='store_true')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    if not args.allow_model_calls:
        parser.error('Pass --allow-model-calls only after checking the configured service and available budget.')
    if args.output.exists():
        parser.error('Choose a new output file so an earlier run is not overwritten.')
    dataset = json.loads(args.dataset.read_text(encoding='utf-8'))
    rows = []
    for case in dataset['cases']:
        headers = {'Content-Type': 'application/json'}
        if os.environ.get('TECHROUTE_ACCESS_TOKEN'):
            headers['Authorization'] = 'Bearer '+os.environ['TECHROUTE_ACCESS_TOKEN']
        request = urllib.request.Request(args.backend.rstrip('/')+'/v2/manual/rag/query',
            data=json.dumps({'manual_id': args.manual_id, 'query': case['query']}).encode(), headers=headers)
        start = time.monotonic()
        with urllib.request.urlopen(request, timeout=65) as response:
            result = json.load(response)['data']
        if result.get('provider') != args.expected_provider:
            raise SystemExit('Provider mismatch; refusing to report a fallback as the requested provider.')
        if args.expected_provider == 'agentarts' and not result.get('execution_id'):
            raise SystemExit('Missing cloud execution receipt; run is not verified.')
        rows.append({'query': case['query'], 'expected_control': case.get('expected_control'),
                     'wall_ms': round((time.monotonic()-start)*1000), 'result': result,
                     'human_grounding_score': None, 'human_answer_correct': None})
        args.output.parent.mkdir(parents=True, exist_ok=True)
        latency = sorted(row['wall_ms'] for row in rows)
        args.output.write_text(json.dumps({'provider': args.expected_provider, 'manual_id': args.manual_id,
            'dataset_type': dataset.get('dataset_type', 'unspecified'), 'completed': len(rows),
            'expected_count': len(dataset['cases']), 'p95_ms': latency[math.ceil(len(latency)*.95)-1],
            'semantic_evaluation': 'pending_human_review', 'cases': rows}, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'Collected {len(rows)} real answers; semantic quality still requires review.')
