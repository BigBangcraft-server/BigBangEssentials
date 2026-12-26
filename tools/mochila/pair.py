def test():
    # The harness supplies two disposable clients, an empty local DB and a fresh world.
    b=Client(root,'AsaLua')
    for client,z in ((a,3),(b,-2)):
        cmd(f'tp {client.name} 0 130 {z} 180 0')
        cmd(f'gamemode survival {client.name}')
        ask(client,'close')
        check(client.name+' no receipt','storage90' not in ask(client,'cmd mochila'))
    cmd('gems admin give AsaSol 50 lab')
    cmd('gems admin give AsaLua 25 lab')
    def buy(client,slot):
        ask(client,'cmd gemas',1.5)
        click(client,38)
        click(client,11)
        click(client,slot)
        click(client,32)
        ask(client,'close')
    def boxes(state):
        assert 'storage90 cursor=0' in state, state
        return {int(k):int(v) for k,v in re.findall(r' s(\d+)=(\d+),',state)}
    buy(a,10)
    check('one paid receipt',count()==1)
    cmd('clear AsaSol')
    cmd('item replace entity AsaSol hotbar.0 with minecraft:emerald 17')
    state=boxes(ask(a,'cmd mochila'))
    check('direct 54',state.get(81)==17 and not any(k<54 for k in state))
    moved=boxes(ask(a,'move 81 0 shift'))
    check('shift deposit',moved.get(0)==17 and 81 not in moved)
    check('other UUID denied','storage90' not in ask(b,'cmd mochila 1'))
    check('second open refused',boxes(ask(a,'cmd mochila'))[0]==17)
    ask(a,'close')
    buy(b,10)
    buy(a,11)
    check('three paid receipts',count()==3 and amount()==0)
    second=boxes(ask(b,'cmd mochila'))
    check('same product isolated',not any(k<54 for k in second))
    cmd('item replace entity AsaSol hotbar.0 with minecraft:diamond 11')
    check('selector',boxes(ask(a,'cmd mochila'))=={0:1,1:1,81:11})
    check('selector opens second',not any(k<54 for k in boxes(ask(a,'move 1 0 left'))))
    check('second deposit',boxes(ask(a,'move 81 0 left'))=={0:11})
    ask(a,'close')
    check('first stable',boxes(ask(a,'cmd mochila 1'))=={0:17})
    check('one withdrawal',boxes(ask(a,'move 0 1 right'))=={0:16,54:1})
    ask(a,'close')
    check('second stable',boxes(ask(a,'cmd mochila 2'))=={0:11,54:1})
    # Simulate the exact pending-restore veto in the private world, never fabricate a real arena inventory.
    import uuid
    raw=bytearray(hashlib.md5(b'OfflinePlayer:AsaSol').digest())
    player_id=str(uuid.UUID(bytes=bytes(raw),version=3))
    vault=root/'world/bigbangeventos/arena-vault'/(player_id+'.nbt')
    vault.parent.mkdir(parents=True,exist_ok=True)
    with vault.open('xb'):
        pass
    try:
        time.sleep(1)
        check('arena pending closes', 'storage90' not in ask(a))
        check('arena pending blocks', 'storage90' not in ask(a,'cmd mochila 1'))
    finally:
        vault.unlink()
    check('after arena',boxes(ask(a,'cmd mochila 1'))=={0:16,54:1})
    check('parallel view unchanged',not any(k<54 for k in boxes(ask(b))))
    ask(a,'close')
    # Save a known baseline, then crash the dedicated fixture immediately after a confirmed transfer.
    b.leave()
    cmd('save-all flush',2)
    check('before crash',boxes(ask(a,'cmd mochila 1'))=={0:16,54:1})
    check('ack before crash',boxes(ask(a,'move 54 0 shift'))=={0:17})
    restart_fixture()
    a.leave()
    restored=Client(root,'AsaSol')
    ask(restored,'close')
    primary=ask(restored,'cmd mochila 1')
    check('first after crash, no duplicate',boxes(primary)=={0:17} and 'i0=minecraft:emerald,' in primary)
    ask(restored,'close')
    secondary=ask(restored,'cmd mochila 2')
    check('second after crash, no duplicate',boxes(secondary)=={0:11} and 'i0=minecraft:diamond,' in secondary)
    ask(restored,'close')
    b=Client(root,'AsaLua')
    ask(b,'close')
    check('other UUID after crash',not any(k<54 for k in boxes(ask(b,'cmd mochila'))))
    for section,length in (('hotbar',9),('inventory',27)):
        for i in range(length):
            cmd(f'item replace entity AsaSol {section}.{i} with minecraft:stone 64',0.05)
    full={0:17,**{i:64 for i in range(54,90)}}
    check('inventory filled',boxes(ask(restored,'cmd mochila 1'))==full)
    check('full inventory',boxes(ask(restored,'move 0 0 shift'))==full)
    restored.leave()
    time.sleep(2)
    again=Client(root,'AsaSol')
    ask(again,'close')
    check('reconnect',boxes(ask(again,'cmd mochila 1'))==full)
    # Disposable SQL fixture only. Restore the amount in finally, leaving receipts intact.
    where=" WHERE purpose='mochila_treinador' AND operation_type='DEBIT' AND status='COMPLETED'"
    try:
        sql('UPDATE bbe_gem_operations SET amount=24'+where)
        time.sleep(3)
        check('revoked both','storage90' not in ask(again) and 'storage90' not in ask(b))
        check('number not reused','storage90' not in ask(again,'cmd mochila 1'))
        check('remaining number opens',boxes(ask(again,'cmd mochila 2'))=={**full,0:11})
        ask(again,'close')
    finally:
        sql('UPDATE bbe_gem_operations SET amount=25'+where)
    check('regrant retains contents',boxes(ask(again,'cmd mochila 1'))==full)
    ask(again,'close')
    ask(again,'cmd mochila 1')
    cmd('execute in minecraft:the_nether run tp AsaSol 0 130 0')
    check('dimension closes','storage90' not in ask(again,'cmd mochila 1'))
    b.leave()
    again.leave()
    assert all(checks.values()),checks
