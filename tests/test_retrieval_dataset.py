import json
from pathlib import Path
from techroute_backend.routers.manual import build_retrieval_chunks, search_chunks


def test_labeled_synthetic_queries_do_not_confuse_shared_single_characters():
    dataset = json.loads((Path(__file__).resolve().parents[1]/'eval/retrieval-cases.json').read_text(encoding='utf-8'))
    chunks = build_retrieval_chunks({'controls': dataset['controls']})
    for case in dataset['cases']:
        result = search_chunks(chunks, case['query'], 4)
        actual = result[0]['control'] if result else None
        assert actual == case['expected_control'], case['query']
