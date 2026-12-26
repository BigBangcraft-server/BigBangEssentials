"""Verify observed deltas. Each directory holds a different isolated server run."""
import re
import sys
from pathlib import Path

root = Path(sys.argv[1])
def read(run, name='server.log'):
    return (root/run/name).read_text()

rev = read('peaceful')
assert 'EDGE revoked sqlite' in rev and 'walk=0.105' in rev
ticks = {int(i):float(v) for i,v in re.findall(r'EDGE delta=(\d+) walk=([.\d]+)',rev)}
assert all(abs(ticks[i]-.1)<1e-6 for i in range(4,9))
assert 'canHit=false afterHit=NOT resolved=false battle=false' in rev
assert 'EDGE rank=rejected' in rev and 'EDGE otherRank=rejected' in rev
print('revocation in ticks', min(i for i,v in ticks.items() if v<.101), 'third-party impact and two ranking submissions blocked')

login = read('porto')
for i in (1,2):
    client = read('porto',f'porto-{i}.log').split('PORTO control=asas desativar')[0]
    assert ('control=asas equipar' in client)==(i==1)
    assert 'selection=14 walk=0.105' in client
    assert re.search(fr'CASE login{i} .*key=wing_14 .*ready=true .*walk=0.105',login)
assert re.search(r'CASE off .*ready=false .*walk=0.100',login)
print('Porto restore without second equip and removal OK')

battle = read('encounters')
assert 'EDGE victory wild=true winners=[4d97e24c-b72a-3151-9d84-1fc1b38d32c6]' in battle
earned = re.findall(r'EDGE earned=(\d+) source=(\w+) xp=(\d+)',battle)
(base,s1,x),(extra,s2,y) = earned
assert s1=='BattleExperienceSource' and s2=='SidemodExperienceSource'
assert int(y)-int(x)==int(extra)==int(base)//20
print('wild victory',base,'+',extra)

capture = read('lane')
assert 'EDGE flight=HIT' in capture and 'EDGE actual outcome=' in capture
before,after = map(float,re.findall(r'EDGE catch (?:HIGHEST|LOWEST) rate=(\S+)',capture))
assert abs(after - min(before*1.05,255))<1e-4
print('native catch rate',before,after)
lane = sys.argv[2] if len(sys.argv)>2 else 'swim1663'
client = read(lane,'porto-2.log')
speeds = []
for section in client.split('PORTO control=swim')[1:]:
    samples = re.findall(r'PORTO tick=(\d+) selection=(\w+) walk=\S+ water=(\S+) swimming=true z=(\S+)',section.split('PORTO lane end')[0])
    last = samples[-40:]
    assert len(last)==40 and int(last[-1][0])-int(last[0][0])==39
    speed = (float(last[-1][-1])-float(last[0][-1]))/39
    print('lane',last[-1][1:3],speed)
    speeds.append(speed)
baseline, swim = speeds
print('movement ratio',swim/baseline)
assert abs(swim/baseline-1.10)<.003
assert re.search(r'CASE maré .*key=wing_07 .*ready=true .*water=0\.[1-9]',read(lane))
assert re.search(r'CASE exit .*water=0\.0',read(lane))
