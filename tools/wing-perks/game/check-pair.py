"""Check the published client and the seven HML20 server artifacts before a game run."""
import hashlib
import io
import json
from pathlib import Path
import sys
from zipfile import ZipFile

CLIENT = '7e88f4b3e988fff8ffc15849076e6d9821024417c09f613cd88352f90aa593b5'
TECHNIC = '97552088c6b120e8c41b1deaf85080137aff98c71a027576848de0c22f9dcca0'
SERVER = {
    'bigminecraftaddons': '3239c1e1caebfbd472de5ccc5368c620aa81d12c85e657843be8b23a64f23ab1',
    'bigbangdungeon': '083e31d4e3edff5f1e897db548108a11e860ca4fb161c6341f9dc526d6989148',
    'bigbangessentials': '5814376d76035f28a8bce4364585a91f80431bbe8a40be1670a3647e53cfa931',
    'bigbangfishing': 'd0ab60ec4713c59edb8c847ddd33c36dbab2775a9de10a659ae81f3932344f67',
    'bigbangleaderboards': 'b00c2526bcc182a1dcd6c54352cf1c81055c18211083fae94e4254c4a8f659c8',
    'bigbangsafari': '9236b74d9b0cea3eaf03975906f79ea2accbe787d6695a39183be4a08af87e6e',
    'bigbangskills': '36f2826dc88a2a01b0a8da1fcd6eb40bf14f521418e9f3a9d567573e1d00f944',
}


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def identity(archive):
    with ZipFile(archive) as jar:
        return json.loads(jar.read('fabric.mod.json'), strict=False)['id']


def verify(server, technic):
    found = {}
    for path in server.glob('*.jar'):
        name = identity(path)
        if name in SERVER:
            if name in found or digest(path) != SERVER[name]:
                raise ValueError(f'Unexpected artifact or duplicate ID {name}')
            found[name] = path
    if found.keys() != SERVER.keys():
        raise ValueError(f'Missing IDs {SERVER.keys() - found.keys()}')
    if digest(technic) != TECHNIC:
        raise ValueError('Unexpected client archive')
    matches = []
    with ZipFile(technic) as pack:
        for path in pack.namelist():
            if path.startswith('mods/') and path.endswith('.jar'):
                data = pack.read(path)
                if identity(io.BytesIO(data)) == 'bigminecraftaddons':
                    matches.append(hashlib.sha256(data).hexdigest())
    if matches != [CLIENT]:
        raise ValueError('Porto client mismatch')
    print('PASS seven HML20 server hashes and Technic 1.0.15 with exactly one Porto client')
    print('Static comparison only. No runtime or deployment assertions.')


if __name__ == '__main__':
    verify(Path(sys.argv[1]), Path(sys.argv[2]))
