"""Convert the November WOK infantry catalog to the six-squad roster."""
import argparse
import copy
import json
from datetime import datetime, timezone
from pathlib import Path


def convert(data):
    if data['format'] != 'wok_infantry_catalog' or data['version'] != 1:
        raise ValueError('Unsupported catalog')
    classes = {c['id']: c for c in data['loadouts']['classes']}
    replaced = removed = 0
    for faction in data['formations']['factions']:
        faction['maxPlayers'] = 50
        for form in faction['formations']:
            form['capacity'] = 50
            if faction['id'] == 'academy' and form['id'] == 'gehenna_jager':
                form['description'] += ' 猎兵队在林地内耐力恢复加快25%，移动速度提高12%，每秒恢复1点生命值。'
            squads = form['squads']
            if [s['callsign'] for s in squads] != ['alpha', 'bravo', 'charlie', 'delta', 'echo']:
                raise ValueError('Expected the original five squads')
            squads.append(dict(copy.deepcopy(squads[-1]), callsign='foxtrot'))
            for rule in form['classes']:
                cid = rule['classId']
                role = classes[cid]
                basic = cid == 'assault' or rule['displayName'] == '步枪兵'
                if basic:
                    rule['squadLimit'] = role['squadLimit'] = 10
                allowed = rule['allowedEntries']
                if faction['id'] == 'academy' and form['id'] == 'gehenna_jager':
                    slot, = [s['id'] for s in role['slotDefinitions'] if s['displayName'] == '护甲']
                    old, new = 'plate_armor_mmac_ranger_green', 'plate_armor_tactec_ranger_green'
                    armor, = [x for x in role['slots'][slot] if x['id'] == old]
                    armor.update(id=new, itemId='wok_infantry_armor:' + new,
                                 displayName='5.11 Tactical TacTec 插板胸挂（丛林绿）')
                    allowed[slot] = [new if x == old else x for x in allowed[slot]]
                    replaced += 1
                # The strict importer rejects dangling references. Never turn a
                # nonempty restriction into an unrestricted slot.
                for slot, ids in list(allowed.items()):
                    valid = {x['id'] for x in role['slots'].get(slot, [])}
                    keep = [x for x in ids if x in valid]
                    if ids and not keep:
                        raise ValueError(f'No valid entries for {cid}/{slot}')
                    removed += len(ids) - len(keep)
                    if keep:
                        allowed[slot] = keep
                    else:
                        del allowed[slot]
                for squad in squads:
                    vehicle = squad['callsign'] in ('echo', 'foxtrot')
                    cap = 4 if vehicle else 10
                    squad.update(capacity=cap, displayName=squad['callsign'].title()
                                 + (' 载具队' if vehicle else ' 步兵队'))
                    if (faction['id'], form['id'], squad['callsign']) == ('academy', 'gehenna_jager', 'delta'):
                        squad['displayName'] = '猎兵队'
                    limits = squad['classLimits']
                    limits[cid] = cap if basic else min(cap, limits.get(cid, rule['squadLimit']))
    if replaced != 6:
        raise ValueError('Expected six Gehenna roles')
    data['exportedAt'] = datetime.now(timezone.utc).isoformat().replace('+00:00', 'Z')
    print(f'TacTec replacements: {replaced}, dangling references removed: {removed}')
    return data


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    result = convert(json.loads(args.source.read_text(encoding='utf-8-sig')))
    with args.destination.open('x', encoding='utf-8') as out:
        json.dump(result, out, ensure_ascii=False, indent=2)
        out.write('\n')
