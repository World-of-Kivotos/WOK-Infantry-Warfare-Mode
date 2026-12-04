"""Stage a local six-squad Millennium configuration without modifying the source instance."""
import copy
import json
from pathlib import Path
import sys
import tomllib

game, snapshot, target = map(Path, sys.argv[1:])
def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))
def save(rel, value):
    p = target / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(value, ensure_ascii=False, indent=2)+'\n', encoding='utf8')
def one(items, key):
    result, = [v for v in items if v['id'] == key]
    return result

cfg = Path('config/wok_infantry')
data = read(game/cfg/'formations.json')
load = read(game/cfg/'loadouts.json')
source = read(snapshot)
fid = 'millennium_seminar_mobile'
academy = one(data['factions'], 'academy')
form = one(academy['formations'], fid)
old = one(one(source['formations']['factions'], 'academy')['formations'], fid)
academy['maxPlayers'] = max(48, academy['maxPlayers'])
form.update(capacity=48, displayName='千禧年研讨会机动部队', category='mechanized',
            description='千禧年研讨会统一组建的机动部队，单兵装备优良，火力强、携弹少。开局配发大量轻型装甲载具，龙骑兵和 MGS 损毁后不再补充。全员下车后获得 30 秒游骑兵增益，可呼叫专属 F15EX 支援。前线仅使用步兵队包。')
caps = form['capabilities']
caps['outpost'] = old['capabilities']['outpost']
caps['rally'] = old['capabilities']['rally']
caps['rally']['maxActive'] = 1
caps['respawn']['mobileSpawnVehicleIds'] = []
caps['support'] = old['capabilities']['support']
form['classes'] = copy.deepcopy(old['classes'])
others = {r['classId'] for side in data['factions'] for f in side['formations']
          if f is not form for r in f['classes']}
for role in form['classes']:
    cid = role['classId']
    pool = copy.deepcopy(one(source['loadouts']['classes'], cid))
    if cid in others:
        raise ValueError('Shared role requires a separate copy: '+cid)
    if role['displayName'] == '步枪兵':
        pool['squadLimit'] = role['squadLimit'] = 10
    for slot, entries in role['allowedEntries'].items():
        missing = set(entries)-{i['id'] for i in pool['slots'][slot]}
        if missing:
            raise ValueError((cid, slot, missing))
    load['classes'] = [c for c in load['classes'] if c['id'] != cid]+[pool]
form['squads'] = []
for call in ('alpha','bravo','charlie','delta','echo','foxtrot'):
    crew = call in ('echo','foxtrot')
    cap = 4 if crew else 10
    form['squads'].append(dict(callsign=call, displayName=call.title()+(' 载具队' if crew else ' 步兵队'),
        capacity=cap, classLimits={r['classId']:min(cap,r['squadLimit']) for r in form['classes']}))
vehicles = form['vehicles']
if not any(v['id']=='m1296_dragoon_4' for v in vehicles):
    vehicles.insert(3,dict(one(vehicles,'m1296_dragoon_3'),id='m1296_dragoon_4',offsetX=-15))
for v in vehicles:
    if v['id'].startswith('m1296_dragoon_'):
        v.update(entityId='dragonrise_reforge:m1296',replenishmentCooldownSeconds=-1)
    elif v['id'].startswith('m1128_mgs_'):
        v.update(entityId='dragonrise_reforge:m1128',replenishmentCooldownSeconds=-1)
assert sorted(v['replenishmentCooldownSeconds'] for v in vehicles)==[-1]*6+[300,300,600]
save(cfg/'formations.json',data)
save(cfg/'loadouts.json',load)
for folder in [game/'defaultconfigs',game/'saves/WOK-Vehicle-Lab/serverconfig']:
    path=folder/'wok_infantry-server.toml'
    text=path.read_text(encoding='utf-8-sig')
    entries=tomllib.loads(text)['supplyTransport']['vehicles']
    ref,=[e for e in entries if e.startswith('wok_vehicles:marder_1a3=')]
    new='dragonrise_reforge:m1296='+ref.split('=',1)[1]
    current=[e for e in entries if e.startswith('dragonrise_reforge:m1296=')]
    if current and current!=[new]:
        raise ValueError(current)
    if not current:
        text=text.replace('"'+ref+'"','"'+ref+'", "'+new+'"',1)
    assert new in tomllib.loads(text)['supplyTransport']['vehicles']
    dst=target/path.relative_to(game)
    dst.parent.mkdir(parents=True,exist_ok=True)
    dst.write_text(text,encoding='utf8')

