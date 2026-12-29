"""The three passenger demo cards retained on the phone on 2026-12-30.

Only used for new demo accounts. Never restore removed cards or overwrite edits.
"""
import json
from datetime import date, timedelta
from pathlib import Path
from .models import DemandGroup, Occurrence, today


def add_default_demands(db, owner_id, start=None):
    fixture = json.loads(Path(__file__).with_suffix('.json').read_text(encoding='utf-8'))
    delta = (start or today()) - date.fromisoformat(fixture['captured_on'])
    created = {}
    for plan in fixture['plans']:
        group = DemandGroup(owner_id=owner_id, title=plan['title'])
        db.add(group)
        db.flush()
        for leg in plan['legs']:
            values = dict(leg)
            key = values.pop('key')
            return_key = values.pop('return_key')
            source_key = values.pop('source_key')
            values['date'] = str(date.fromisoformat(values['date']) + delta)
            if values['date_end']:
                values['date_end'] = str(date.fromisoformat(values['date_end']) + delta)
            occurrence = Occurrence(
                owner_id=owner_id, group_id=group.id,
                return_of_id=created[return_key].id if return_key else None,
                source_occurrence_id=created[source_key].id if source_key else None,
                **values,
            )
            db.add(occurrence)
            db.flush()
            created[key] = occurrence
    return list(created.values())
