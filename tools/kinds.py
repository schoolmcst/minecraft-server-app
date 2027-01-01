#!/usr/bin/env python3
"""Tests only. Every way to play that the launcher offers: it sets one up, then the game starts from the files it wrote, the way the
Minecraft Launcher does that, and has to get to its main menu.
      kinds.py <folder with the release> <folder for pictures> <what>...
What is loader:version (forge:1.20.1, neoforge:26.4.1, vanilla:1.21.11, fabric:1.20.1, oxygen:26.4.1), pack:<name at Modrinth>, or
broken:loader:version, where a mod is missing and the launcher has to notice, join:loader:version, which goes straight onto a server,
looks:loader:version, with a shader and a texture pack, or look: pictures of every page of the launcher."""
import glob, http.server, io, json, os, re, shutil, socket, struct, subprocess, sys, threading, time, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import runtime

DIST, PICS, WHAT = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2]), sys.argv[3:]
WIN = os.name == 'nt'
# A space and an accent, like many user names. (On Linux, 1.14 to 1.18 can't start from a folder with an accent, whoever starts them.)
WORK = os.path.join(os.environ.get('RUNNER_TEMP', '/tmp'), 'Zoé kinds' if WIN else 'Zoe kinds')
MC, HOME = os.path.join(WORK, '.minecraft'), os.path.join(WORK, 'OXYGEN')
os.makedirs(PICS, exist_ok=True)
os.makedirs(MC, exist_ok=True)
sys.stdout.reconfigure(encoding='utf-8', errors='replace', line_buffering=True)
# What the Minecraft Launcher tells Java for versions that don't say it themselves
OLD = '-Xmx2G -XX:+UnlockExperimentalVMOptions -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M'


class Files(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a):
        super().__init__(*a, directory=DIST)

    def log_message(self, *a):
        pass


threading.Thread(target=http.server.ThreadingHTTPServer(('127.0.0.1', 8094), Files).serve_forever, daemon=True).start()
json.dump({'profiles': {'mine': {'name': 'My own', 'type': 'latest-release', 'lastVersionId': 'latest-release'}}, 'settings': {}, 'version': 6}, open(os.path.join(MC, 'launcher_profiles.json'), 'w'))


def get(url, path, sha1=None):
    import hashlib
    if os.path.exists(path) and (sha1 is None or hashlib.sha1(open(path, 'rb').read()).hexdigest() == sha1):
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    try:
        data = runtime.get(url, sha1)
    except OSError as e:
        raise RuntimeError(f'{url}: {e}')
    with open(path, 'wb') as f:
        f.write(data)
    return path


def allowed(rules):
    ok = not rules
    for r in rules or []:
        o = r.get('os', {})
        if 'features' not in r and o.get('name') in (None, 'windows' if WIN else 'linux') and o.get('arch') in (None, 'x86_64') and 'max' not in o.get('versionRange', {}) and 'version' not in o:
            ok = r['action'] == 'allow'
    return ok


def given(args):
    out = []
    for a in args:
        if isinstance(a, str):
            out.append(a)
        elif allowed(a.get('rules')):
            out += [a['value']] if isinstance(a['value'], str) else a['value']
    return out


def version(vid):
    """A version file, with the one it builds on."""
    p = os.path.join(MC, 'versions', vid, vid + '.json')
    if not os.path.exists(p):
        manifest = json.load(open(get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', os.path.join(WORK, 'manifest.json')), encoding='utf-8'))
        e = next(v for v in manifest['versions'] if v['id'] == vid)
        get(e['url'], p, e['sha1'])
    v = json.load(open(p, encoding='utf-8'))
    return v, version(v['inheritsFrom'])[0] if 'inheritsFrom' in v else None


def java_of(component):
    folder = os.path.join(WORK, 'runtime', component)
    path = os.path.join(folder, 'bin', 'java.exe' if WIN else 'java')
    if not os.path.exists(path):
        runtime.fetch(folder, component)
        beside = os.path.dirname(shutil.which('java'))
        for f in ('opengl32.dll', 'libgallium_wgl.dll'):  # the graphics driver of these tests has to be next to it
            if WIN and os.path.exists(os.path.join(beside, f)):
                shutil.copy(os.path.join(beside, f), os.path.dirname(path))
    return path


def command(entry):
    """What the Minecraft Launcher would start for this entry of its list."""
    vid = entry['lastVersionId']
    own, base = version(vid)
    game = base or own
    place = entry.get('gameDir', MC)
    natives = os.path.join(MC, 'bin', vid)
    shutil.rmtree(natives, ignore_errors=True)
    for d in ('java', 'jna', 'lwjgl', 'netty'):
        os.makedirs(os.path.join(natives, d), exist_ok=True)
    cp, seen, missing = [], set(), []
    for lib in (own['libraries'] if base else []) + game['libraries']:
        if not allowed(lib.get('rules')):
            continue
        p = lib['name'].split('@')[0].split(':')
        d = lib.get('downloads', {})
        kind = lib.get('natives', {}).get('windows' if WIN else 'linux')
        if kind and 'classifiers' in d:
            n = d['classifiers'][kind.replace('${arch}', '64')]
            with zipfile.ZipFile(get(n['url'], os.path.join(MC, 'libraries', *n['path'].split('/')), n['sha1'])) as z:
                for f in z.namelist():
                    if not f.startswith('META-INF') and not f.endswith('/'):
                        open(os.path.join(natives, os.path.basename(f)), 'wb').write(z.read(f))
        key = (p[0], p[1], p[3] if len(p) > 3 else '')
        if key in seen:
            continue
        seen.add(key)
        art = d.get('artifact')
        if not art and (d or kind):
            if kind and not d:
                raise RuntimeError(f'{lib["name"]}: system files without a place to get them')
            continue
        rel = art['path'] if art else f"{p[0].replace('.', '/')}/{p[1]}/{p[2]}/{p[1]}-{p[2]}{'-' + p[3] if len(p) > 3 else ''}.jar"
        path = os.path.join(MC, 'libraries', *rel.split('/'))
        if not os.path.exists(path):
            url = art['url'] if art else lib.get('url', 'https://libraries.minecraft.net/') + rel
            if not url:
                missing.append(lib['name'])
                continue
            get(url, path, art and art['sha1'])
        cp.append(path)
    if missing:
        raise RuntimeError(f'only an installer can make these, and they are not there: {missing}')
    c = game['downloads']['client']
    fabric = 'fabricmc' in own['mainClass'] or 'quiltmc' in own['mainClass']
    jar = game['id'] if fabric or not base else vid  # it keeps the game under the name of the version it starts
    cp.append(get(c['url'], os.path.join(MC, 'versions', jar, jar + '.jar'), c['sha1']))
    index = game['assetIndex']
    folder = os.path.join(WORK, 'assets')
    full = json.load(open(get(index['url'], os.path.join(folder, 'full', index['id'] + '.json'), index['sha1']), encoding='utf-8'))
    keep = {k: v for k, v in full['objects'].items() if not re.search(r'sounds?3?/|/lang/|/music/', k) or 'en_us' in k.lower()}  # sounds would be hundreds of megabytes
    os.makedirs(os.path.join(folder, 'indexes'), exist_ok=True)
    json.dump({**full, 'objects': keep}, open(os.path.join(folder, 'indexes', index['id'] + '.json'), 'w'))
    import concurrent.futures
    with concurrent.futures.ThreadPoolExecutor(24) as pool:
        list(pool.map(lambda h: get(f'https://resources.download.minecraft.net/{h[:2]}/{h}', os.path.join(folder, 'objects', h[:2], h), h), {v['hash'] for v in keep.values()}))
    assets = folder
    if full.get('virtual') or full.get('map_to_resources'):
        flat = assets = os.path.join(folder, 'virtual', index['id'])
        for k, v in keep.items():
            to = os.path.join(flat, *k.split('/'))
            os.makedirs(os.path.dirname(to), exist_ok=True)
            shutil.copy(os.path.join(folder, 'objects', v['hash'][:2], v['hash']), to)
    args = own.get('arguments', {}), (game.get('arguments', {}) if base else {})
    defaults = given(game.get('arguments', {}).get('default-user-jvm', []))
    jvm = entry['javaArgs'].split() if 'javaArgs' in entry else defaults or OLD.split()
    first = given(args[1].get('jvm', [])) or (given(args[0].get('jvm', [])) if not base else []) or ['-Djava.library.path=${natives_directory}', '-cp', '${classpath}']
    jvm = jvm + first + (given(args[0].get('jvm', [])) if base else [])
    old = own.get('minecraftArguments') or game.get('minecraftArguments')
    say = old.split() if old else given(args[1].get('game', [])) + given(args[0].get('game', []))
    fill = {'natives_directory': natives, 'launcher_name': 'minecraft-launcher', 'launcher_version': '3', 'classpath': os.pathsep.join(cp), 'classpath_separator': os.pathsep, 'library_directory': os.path.join(MC, 'libraries'),
            'version_name': vid, 'auth_player_name': 'Player0', 'game_directory': place, 'assets_root': folder, 'game_assets': assets, 'assets_index_name': index['id'], 'auth_uuid': '0' * 32, 'auth_access_token': '0', 'auth_session': '0',
            'user_type': 'legacy', 'user_properties': '{}', 'version_type': 'release', 'clientid': '0', 'auth_xuid': '0'}
    jvm, say = ([re.sub(r'\$\{(\w+)\}', lambda m: fill[m[1]], a) for a in l] for l in (jvm, say))
    print(len(cp), 'libraries;', *(a for a in jvm if a.startswith('-X')))
    return [java_of(game.get('javaVersion', {}).get('component', 'jre-legacy')), '-Drenderpearl.vulkan.allowcpudevice=true', '-Dmixin.debug.export=false', *jvm, own['mainClass'], *say, '--width', '854', '--height', '480'], place


def picture(name):
    to = os.path.join(PICS, f'kind-{name}.png')
    if WIN:
        from PIL import ImageGrab
        ImageGrab.grab().save(to)
    else:
        subprocess.run(['import', '-window', 'root', to])


READY = r'Sound engine started|SoundSystem|Sound Library|Created: \d+x\d+.*(gui|particles)|OpenAL initialized|Reloading ResourceManager.*\n(.*\n)*.*Created: .*blocks'


def launcher(*args):
    """The launcher without its window."""
    r = subprocess.run(['java', '-Dstdout.encoding=UTF-8', '-Dstderr.encoding=UTF-8', '-Doxygen.home=' + HOME, '-Doxygen.minecraft=' + MC, '-Doxygen.release=http://localhost:8094/', '-Doxygen.noupdate=true', '-jar', os.path.join(DIST, 'oxygen-launcher.jar'),
                           *args], capture_output=True, text=True, encoding='utf-8', errors='replace')
    if r.returncode:
        for f in glob.glob(os.path.join(glob.escape(HOME), 'loaders', '*', 'installer.txt')):
            print(f, open(f, encoding='utf-8', errors='replace').read()[-2500:])
    return r


class Server:
    """A stand-in for a Minecraft server: it answers the question of the server list, and writes down who comes to play."""
    def __init__(self, port, name, protocol, people=()):
        self.came, self.asked = [], 0
        self.says = {'version': {'name': name, 'protocol': protocol}, 'players': {'max': 20, 'online': len(people), 'sample': [{'name': n, 'id': f'11111111-1111-1111-1111-11111111111{i}'} for i, n in enumerate(people)]}, 'description': {'text': 'A server for tests'}}
        self.s = socket.create_server(('127.0.0.1', port))
        threading.Thread(target=self.serve, daemon=True).start()

    def serve(self):
        while True:
            try:
                c, _ = self.s.accept()
            except OSError:
                return
            threading.Thread(target=self.one, args=(c,), daemon=True).start()

    @staticmethod
    def number(f):
        v = 0
        for i in range(5):
            b = f.read(1)[0]
            v |= (b & 127) << 7 * i
            if not b & 128:
                return v

    @staticmethod
    def packed(v):
        out = b''
        while v > 127:
            out += bytes([v & 127 | 128])
            v >>= 7
        return out + bytes([v])

    def one(self, c):
        try:
            f = c.makefile('rb')
            text = lambda d: d.read(self.number(d)).decode()
            packet = lambda: io.BytesIO(f.read(self.number(f)))
            send = lambda b: c.sendall(self.packed(len(b)) + b)
            say = lambda o: send(b'\0' + self.packed(len(json.dumps(o))) + json.dumps(o).encode())
            d = packet()
            self.number(d)
            protocol, host = self.number(d), text(d)
            d.read(2)
            if self.number(d) == 1:
                self.asked += 1
                packet()
                say(self.says)
                d = packet()
                send(d.getvalue())
            else:
                d = packet()
                self.number(d)
                self.came.append((protocol, text(d), host))
                say({'text': 'You were here'})
                time.sleep(1)
        except (OSError, IndexError):
            pass
        c.close()


def numbers():
    return {l.split()[0]: int(l.split()[1]) for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'launcher', 'res', 'versions.txt')) if l[0] != '#'}


PORTS = []


def straight(kind, v):
    """Straight onto a server: the game has to knock there by itself, with the right version."""
    print(f'\n===== join:{kind}:{v}')
    port = 25600 + len(PORTS)
    PORTS.append(port)
    server = Server(port, 'Paper ' + v, numbers()[v], ('Maple', '.Juno'))
    try:
        print(launcher('--prepare', v, '--with', kind, '--ask', f'127.0.0.1:{port}').stdout[-600:])
        r = launcher('--prepare', v, '--with', kind, '--on', f'127.0.0.1:{port}')
        print(r.stdout[-600:], r.stderr[-1500:])
        all = json.load(open(os.path.join(MC, 'launcher_profiles.json'), encoding='utf-8'))['profiles']
        cmd, place = command(max(all.values(), key=lambda p: p.get('lastUsed', '')))
        print('says', cmd[-8:])
        if numbers()[v] >= 763:  # somebody who has seen the game's welcome page; it comes only once, and before everything else
            with open(os.path.join(place, 'options.txt'), 'a', encoding='utf-8') as f:
                f.write('onboardAccessibility:false\n')
        log = os.path.join(PICS, f'join-{kind}-{v}.log')
        p = subprocess.Popen(cmd, cwd=place, stdout=open(log, 'wb'), stderr=subprocess.STDOUT)
        end = time.time() + 420
        while p.poll() is None and time.time() < end and not server.came:
            time.sleep(1)
        time.sleep(5)
        code = p.poll()
        picture(f'join-{kind}-{v}')
        p.kill()
        p.wait()
        print('came:', server.came, 'asked:', server.asked)
        print('\n'.join(l[:230] for l in open(log, encoding='utf-8', errors='replace').read().splitlines() if re.search(r'Connecting to|ignored arg|Disconnect|/FATAL', l)))
        if not server.came:
            print(open(log, encoding='utf-8', errors='replace').read()[-3500:])
            return f'nobody came to the server ({code})'
        return None if server.came[0][:2] == (numbers()[v], 'Player0') else 'somebody else came to the server'
    finally:
        server.s.close()


def looks(kind, v):
    """With a shader and a texture pack from Modrinth switched on in the launcher, the game has to load both."""
    print(f'\n===== looks:{kind}:{v}')
    r = launcher('--prepare', v, '--with', kind, '--shader', 'complementary-reimagined', '--texture', 'fresh-animations')
    print(r.stdout[-1500:], r.stderr[-1500:])
    if r.returncode:
        return 'the launcher could not get them'
    all = json.load(open(os.path.join(MC, 'launcher_profiles.json'), encoding='utf-8'))['profiles']
    cmd, place = command(max(all.values(), key=lambda p: p.get('lastUsed', '')))
    log = os.path.join(PICS, f'looks-{kind}-{v}.log')
    p = subprocess.Popen(cmd, cwd=place, stdout=open(log, 'wb'), stderr=subprocess.STDOUT)
    end, text = time.time() + 420, ''
    while p.poll() is None and time.time() < end and not re.search(READY, text):
        time.sleep(2)
        text = open(log, encoding='utf-8', errors='replace').read()
    time.sleep(15)
    picture(f'looks-{kind}-{v}')
    p.kill()
    p.wait()
    text = open(log, encoding='utf-8', errors='replace').read()
    print('\n'.join(l[:400] for l in text.splitlines() if re.search(r'[Ss]haderpack|[Ss]hader pack|Reloading ResourceManager|resource pack', l)))
    if not re.search(r'(?i)shader ?pack: ?ComplementaryReimagined', text):
        return 'the shader is not on'
    return None if re.search(r'Reloading ResourceManager.*FreshAnimations', text) else 'the texture pack is not on'


def broken(kind, v):
    """A mod that can't work because another one is missing: does the launcher say so in plain words?"""
    print(f'\n===== broken:{kind}:{v}')
    r = launcher('--prepare', v, '--with', kind)
    place = re.search(r'^start (\S+) in (.*)$', r.stdout, re.M)[2]
    mods = os.path.join(place, 'mods') if place != MC else os.path.join(MC, 'oxygen', v, 'mods')
    if kind == 'fabric':  # Iris can't do without Sodium
        for f in os.listdir(mods):
            if f.startswith('sodium'):
                os.remove(os.path.join(mods, f))
    else:  # Waystones can't do without Balm
        files = json.loads(runtime.get(f'https://api.modrinth.com/v2/project/waystones/version?loaders=%5B%22{kind}%22%5D&game_versions=%5B%22{v}%22%5D'))[0]['files']
        get(files[0]['url'], os.path.join(mods, files[0]['filename']))
    all = json.load(open(os.path.join(MC, 'launcher_profiles.json'), encoding='utf-8'))['profiles']
    cmd, place = command(max(all.values(), key=lambda p: p.get('lastUsed', '')))
    since = int(time.time() * 1000) - 1000
    log = os.path.join(PICS, f'broken-{kind}-{v}.log')
    p = subprocess.Popen(cmd, cwd=place, stdout=open(log, 'wb'), stderr=subprocess.STDOUT)
    end = time.time() + 90
    while p.poll() is None and time.time() < end and not re.search(r'ncompatible mod|mandatory dependencies', open(log, encoding='utf-8', errors='replace').read()):
        time.sleep(1)
    time.sleep(6)
    picture(f'broken-{kind}-{v}')
    p.kill()
    p.wait()
    print('\n'.join(l[:250] for l in open(log, encoding='utf-8', errors='replace').read().splitlines() if re.search(r'requires|Requested by|ncompatible|solution|crash', l))[:2500])
    r = launcher('--prepare', v, '--with', kind, '--why', str(since))
    print(r.stdout[-2600:], r.stderr[-1500:])
    return None if re.search(r'why .*needs another mod, and that isn.t here', r.stdout) else 'the launcher does not know why it did not start'


def look():
    """Opens the launcher and goes through all its pages with the real mouse, for pictures with everything from the internet in them."""
    from window import Window
    print('\n===== look')
    told = os.path.join(WORK, 'told.txt')
    print(launcher('--prepare', '26.4.1', '--with', 'fabric').stdout[-300:])  # so that there are some mods to see
    print(launcher('--prepare', '26.4.1', '--with', 'fabric', '--ask', 'hypixel.net').stdout[-400:])  # its address is only a sign that points to another one
    friends, big = Server(25591, 'Paper 26.4.1', numbers()['26.4.1'], ('Maple', '.Juno')), Server(25592, 'Paper 1.21.11', numbers()['1.21.11'])
    text = lambda x: struct.pack('>H', len(x.encode())) + x.encode()
    with open(os.path.join(MC, 'servers.dat'), 'wb') as f:
        f.write(b'\x0a\0\0\x09' + text('servers') + b'\x0a' + struct.pack('>i', 3) + b''.join(b'\x08' + text('name') + text(n) + b'\x08' + text('ip') + text(ip) + b'\0' for n, ip in (('Friends', 'localhost:25591'), ('Building club', 'localhost:25592'), ('Hypixel', 'hypixel.net'))) + b'\0')
    large = [] if WIN else ['-Dsun.java2d.uiScale.enabled=true', '-Dsun.java2d.uiScale=2']  # sharp pictures
    p = subprocess.Popen(['java', *large, '-Doxygen.home=' + HOME, '-Doxygen.minecraft=' + MC, '-Doxygen.release=http://localhost:8094/', '-Doxygen.noupdate=true', '-Doxygen.tell=' + told, '-jar', os.path.join(DIST, 'oxygen-launcher.jar')],
                         stdout=open(os.path.join(PICS, 'look.log'), 'wb'), stderr=subprocess.STDOUT)
    w = Window(p.pid, PICS, 'OXYGEN', None)
    end = time.time() + 60
    while time.time() < end and not w.find():
        time.sleep(1)
    time.sleep(8)
    try:
        w.picture('look-main')
        for steps, name, secs in ((['Modpacks'], 'packs', 9), (['Adventure'], 'packs-adventure', 9), (['Close', 'Forge', 'Change version'], 'versions-forge', 1), (['Vanilla', 'Snapshots'], 'versions-snapshots', 1),
                                  (['Close', 'Fabric', 'Mods', 'Popular'], 'mods', 9), (['Magic'], 'mods-magic', 9), (['Yours'], 'mods-yours', 3), (['Close', 'Shaders'], 'shaders', 9), (['Textures'], 'textures', 9),
                                  (['Close', 'All servers'], 'servers', 4), (['Close', 'Worlds'], 'worlds', 1), (['Close', 'Pictures'], 'photos', 2), (['Close', 'NeoForge'], 'neoforge', 1)):
            for x in steps:
                w.press(told, x)
            time.sleep(secs)
            w.picture('look-' + name)
            print(name, [n[0] for n in w.told(told)][:40])
        # one mod with what it needs, by its plus
        w.press(told, 'Fabric')
        w.press(told, 'Mods')
        w.press(told, 'Popular')
        time.sleep(4)
        nice, got = ['Mouse Tweaks', 'AppleSkin', 'Jade \U0001f50d', 'Jade', 'Simple Voice Chat', 'Sound Physics Remastered', 'Mod Menu', "Biomes O' Plenty", 'Euphoria Patches', 'No Chat Reports', 'Just Enough Items (JEI)'], []
        for tile, x, y in w.told(told):
            if tile[5:] in nice and len(got) < 4:
                w.click(x, y)
                got.append(tile)
                time.sleep(6)
        w.press(told, 'Yours')
        time.sleep(3)
        w.move(5, 5)
        w.picture('look-mod-added')
        there = [n[0] for n in w.told(told)]
        print('added', got, there)
        if not got or not all(g in there for g in got):
            return 'the mods did not arrive'
    except RuntimeError as e:
        w.picture('look-stuck')
        return str(e)
    finally:
        p.kill()
        print(open(os.path.join(PICS, 'look.log'), encoding='utf-8', errors='replace').read()[-3000:])


def play(what):
    if what == 'look':
        return look()
    kind, v = what.split(':', 1)
    if kind in ('broken', 'join', 'looks'):
        return {'broken': broken, 'join': straight, 'looks': looks}[kind](*v.split(':'))
    name = what.replace(':', '-')
    print(f'\n===== {what}')
    start = time.time()
    r = launcher('--prepare', *(['any', '--pack', v] if kind == 'pack' else [v, '--with', kind]))
    print(r.stdout[-1800:], r.stderr[-2500:])
    m = re.search(r'^start (\S+) in (.*)$', r.stdout, re.M)
    if r.returncode or not m:
        return 'the launcher could not set it up'
    print(f'set up in {time.time() - start:.0f} s')
    mods = os.path.join(m[2], 'mods') if m[2] != MC else os.path.join(MC, 'oxygen', v, 'mods')
    print('mods:', *sorted(os.listdir(mods))[:60] if os.path.isdir(mods) else ['none'])
    all = json.load(open(os.path.join(MC, 'launcher_profiles.json'), encoding='utf-8'))['profiles']
    entry = max(all.values(), key=lambda p: p.get('lastUsed', ''))
    print(entry['name'], '|', entry['lastVersionId'], '|', entry.get('gameDir'), '|', entry.get('javaArgs'))
    if 'mine' not in all or entry['lastVersionId'] != m[1]:
        return 'the list of the Minecraft Launcher is wrong'
    try:
        cmd, place = command(entry)
    except Exception as e:
        return repr(e)
    log = os.path.join(PICS, f'kind-{name}.log')
    start = time.time()
    p = subprocess.Popen(cmd, cwd=place, stdout=open(log, 'wb'), stderr=subprocess.STDOUT)
    text, ready = '', None
    while p.poll() is None and time.time() - start < 420:
        time.sleep(2)
        text = open(log, encoding='utf-8', errors='replace').read()
        if ready is None and re.search(READY, text):
            ready = time.time()
            print(f'its menu came after {ready - start:.0f} s')
        if ready and time.time() - ready > 25:
            break
    code = p.poll()
    picture(name)
    p.kill()
    p.wait()
    for f in glob.glob(os.path.join(glob.escape(place), 'crash-reports', '*')) + glob.glob(os.path.join(glob.escape(place), 'hs_err*')):
        shutil.copy(f, os.path.join(PICS, f'kind-{name}-{os.path.basename(f)}'))
        code = code or 'crashed'
        print(open(f, encoding='utf-8', errors='replace').read()[:3000])
    print('\n'.join(l[:230] for l in text.splitlines() if re.search(r'Loading \d+ mods|Backend library|OpenGL|LWJGL Version|OXYGEN screen|/FATAL|Failed|Missing|missing or unsupported', l))[-3500:])
    if code is not None:
        print(text[-5000:])
        return f'the game ended with {code}'
    return None if ready else 'its menu never came'


bad = {}
for w in WHAT:
    try:
        why = play(w)
    except Exception as e:
        why = repr(e)
    if why:
        print('FAILED:', w, why)
        bad[w] = why
print('\nfine:', [w for w in WHAT if w not in bad])
if bad:
    print('not:', json.dumps(bad, indent=1))
    sys.exit(1)
