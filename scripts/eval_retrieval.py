"""Offline labeled retrieval regression, not a claim about real-world AI accuracy."""
import argparse
import json
import time
import math
from pathlib import Path
from techroute_backend.routers.manual import build_retrieval_chunks, search_chunks


def evaluate(dataset):
    chunks = build_retrieval_chunks({'controls': dataset['controls']})
    rows = []
    for case in dataset['cases']:
        started = time.perf_counter()
        result = search_chunks(chunks, case['query'], 4)
        actual = result[0]['control'] if result else None
        rows.append({**case, 'actual_control': actual, 'passed': actual == case['expected_control'],
                     'latency_ms': (time.perf_counter()-started)*1000})
    latency = sorted(r['latency_ms'] for r in rows)
    return {'dataset_type': dataset['dataset_type'], 'provider': 'local_retrieval',
            'p95_ms': latency[max(0, math.ceil(len(latency)*.95)-1)] if latency else None,
            'sample_count': len(rows), 'passed': sum(r['passed'] for r in rows), 'cases': rows}


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--dataset', type=Path, default=Path(__file__).resolve().parents[1]/'eval/retrieval-cases.json')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    result = evaluate(json.loads(args.dataset.read_text(encoding='utf-8')))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f"Synthetic regression: {result['passed']}/{result['sample_count']}")
    raise SystemExit(0 if result['passed'] == result['sample_count'] else 1)
