"""Check per-player observed values, not just flag acceptance."""
from pathlib import Path
import re
import sys

log=Path(sys.argv[1]).read_text()
def require(pattern):
    if not re.search(pattern,log):
        raise SystemExit("Missing "+pattern)
require('MULTI purchases=15[+]1 balances=0,0 pvp=true external=false')
require('PROBE rights=.*sales=true')
require(r'MULTI unowned other=0\.100.*key= *\n')
require('MULTI both other=0.105.*key=wing_14')
require('CASE both .*key=wing_14 .*ready=true .*walk=0.105')
require('MULTI stopped other=0.100')
require('CASE stopped .*ready=false .*walk=0.100')
require('CASE restored .*ready=true .*walk=0.105')
require('CASE instance=false')
require('CASE league=false')
require('CASE event joined=true eligible=false')
require('MULTI rankedDelay=100')
require('EDGE revoked sqlite')
require('CASE dry=0.0')
if len(re.findall(r'CASE swap .*ready=false .*walk=0\.100.*mine=1\.0 water=0\.0',log))!=13:
    raise SystemExit("Expected all 13 swaps to remove previous attributes")
if 'AssertionError' in log: raise SystemExit('Fixture assertion')
require('MULTI off other=0.105')
require('CASE off .*ready=false .*walk=0.100')
require('MULTI end other=0.100')
print('Two owners, denied unowned, PvP, league, instance, event, ranked rod, independent revocation and removal PASS')
for i,pattern in {1:'hunger=',3:'fish=98',5:'regen=1.1',6:'mine=1.05',7:'efficiency=0.062',8:'rocket=2',9:'egg raw=980 final=978',10:'wheat=1 broken=true',11:'fall=9.0',12:'catch=100.0 count=2',13:'catch=105.0 count=1',14:'walk=0.105',15:'pvw=true players=1'}.items():
    marker=f'MULTI {i} other=0.105'
    require(marker)
    segment=log.split(marker,1)[1].split('MULTI swap',1)[0]
    if not re.search(fr'CASE {i} .*key=wing_{i:02d} .*ready=true',segment) or pattern not in segment:
        raise SystemExit(f'No measurement for {i}')
    if i==1:
        value=float(re.search(r'hunger=([.0-9]+)',segment).group(1))
        if abs(value-.09)>1e-6:raise SystemExit('Hunger')
    if i==15:
        a,b,c=map(int,re.findall(r'CASE xp(?: base)?=(\d+)',segment))
        if b-a!=100 or c-b!=5:raise SystemExit('XP')
    print(f'wing_{i:02d} with second synthetic receipt active PASS')
def during(a,b):
    return log.split("MULTI "+a+" other=",1)[1].split("MULTI "+b+" other=",1)[0]
near=during("overlap","separate")
require('CASE overlap .*key=wing_04 .*ready=true')
require(r'MULTI separate .*\n.*MULTI nearby=[1-9]')
if 'natural LOCAL_' in near: raise SystemExit('Overlap bonus')
for model,name,minimum,maximum in [(4,'SHINY',16,64),(2,'SPAWN',16,32)]:
    sub=during("separate" if model==4 else "band2","observed"+str(model))
    rolls=re.findall(fr'natural LOCAL_{name} d2=(\S+) base=(\S+) adjusted=(\S+) sequence=',sub)
    if not rolls:raise SystemExit('No native roll for '+name)
    for d,base,adj in rolls:
        if not minimum**2<=float(d)<=maximum**2 or abs(float(adj)/float(base)-1.1)>1e-5:
            raise SystemExit('Range or multiplier '+name)
    print(name,rolls,'PASS')
require('CASE final .*key= .*ready=false')

require('MULTI rejoin other=0.100')
require('MULTI recovered other=0.105.*key=wing_14')
print('Rejoin cooldown and return PASS')
