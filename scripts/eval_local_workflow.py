"""Compare local retrieval and the actual local role workflow on labeled fixtures.
By default no model API is called; --live-model explicitly permits model calls.
"""
import argparse
import json
import math
import tempfile
import time
from pathlib import Path
from unittest.mock import patch
from techroute_backend.services import local_agents, storage
from techroute_backend.routers.manual import build_retrieval_chunks, search_chunks


def evaluate(dataset, use_model=False):
    rows = []
    chunks = build_retrieval_chunks({'controls': dataset['controls']})
    with tempfile.TemporaryDirectory() as directory, patch.object(storage, 'QA_DIR', Path(directory)), patch.object(storage, 'DATA_ROOT', Path(directory)):
        storage.save_json(Path(directory)/'evaluation.json', {'knowledge': {'source': 'synthetic_evaluation'}, 'chunks': chunks})
        for case in dataset['cases']:
            start = time.perf_counter()
            baseline = search_chunks(chunks, case['query'], 4)
            baseline_ms = (time.perf_counter()-start)*1000
            result = local_agents.run(case['query'], 'evaluation', use_model=use_model)
            actual = result['matched_control'] or None
            rows.append({'query': case['query'], 'expected_control': case['expected_control'],
                         'retrieval_passed': (baseline[0]['control'] if baseline else None) == case['expected_control'],
                         'workflow_passed': actual == case['expected_control'], 'retrieval_ms': baseline_ms,
                         'workflow_ms': result['latency_ms'], 'fallback_reason': result['fallback_reason'],
                         'model_provider': result['model_provider'], 'trace': result['trace']})
    latencies = sorted(row['workflow_ms'] for row in rows)
    return {'dataset_type': dataset['dataset_type'], 'comparison': 'local_retrieval_vs_local_role_workflow_NOT_cloud_AB',
            'model_calls_enabled': use_model, 'sample_count': len(rows),
            'retrieval_passed': sum(row['retrieval_passed'] for row in rows),
            'workflow_passed': sum(row['workflow_passed'] for row in rows),
            'workflow_p95_ms': latencies[max(0, math.ceil(len(rows)*.95)-1)] if rows else None, 'cases': rows}


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--dataset', type=Path, default=Path(__file__).resolve().parents[1]/'eval/retrieval-cases.json')
    parser.add_argument('--live-model', action='store_true')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    result = evaluate(json.loads(args.dataset.read_text(encoding='utf-8')), args.live_model)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f"Local workflow: {result['workflow_passed']}/{result['sample_count']}; model enabled={args.live_model}")
    raise SystemExit(0 if result['workflow_passed']==result['sample_count'] else 1)
