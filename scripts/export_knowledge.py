"""Export one real imported manual for later platform knowledge ingestion.

No cloud API is called; the manifest explicitly records that upload is pending.
"""
import argparse
import hashlib
import json
from pathlib import Path
from techroute_backend.services import storage


def export(manual_id, output):
    source = storage.record_path(storage.QA_DIR, manual_id, '.json')
    index = storage.load_json(source) if source else None
    if not index or (index.get('knowledge') or {}).get('source') in {'barcode_auto_created', 'preset_barcode_library'}:
        raise ValueError('A real imported manual is required.')
    chunks = index.get('chunks', [])
    if not chunks:
        raise ValueError('Manual has no knowledge chunks.')
    output = Path(output)
    output.mkdir(parents=True, exist_ok=False)
    corpus = '\n\n'.join(f"manual_id={manual_id}; evidence_id={c['id']}; " +
        (f"page={c['page_no']}" if c.get('page_no', 0) > 0 else 'page=unknown') + '\n' + c['text'] for c in chunks)
    (output/'manual.txt').write_text(corpus, encoding='utf-8')
    (output/'chunks.jsonl').write_text(''.join(json.dumps({'manual_id': manual_id, **c}, ensure_ascii=False)+'\n' for c in chunks), encoding='utf-8')
    manifest = {'manual_id': manual_id, 'chunk_count': len(chunks),
                'corpus_sha256': hashlib.sha256(corpus.encode()).hexdigest(),
                'source': 'imported_local_manual', 'platform_ingestion': 'not_performed',
                'platform_verification_required': ['knowledge_base_id', 'document_id', 'published_version', 'retrieval_receipt']}
    (output/'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding='utf-8')
    return manifest


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--manual-id', required=True)
    parser.add_argument('--output', type=Path, required=True, help='New output directory; existing data is not overwritten')
    args = parser.parse_args()
    print(json.dumps(export(args.manual_id, args.output), ensure_ascii=False))
