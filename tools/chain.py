#!/usr/bin/env python3
"""Tests only. Plays the whole chain the way a player does, on Linux and on Windows:
   the launcher sets versions up, the game starts from the file it wrote, a modded world gets made, the game restarts into it,
   and at the end everything again with real clicks and key presses, without any test tool.
      chain.py <folder with the release and test jars> <folder for pictures> [assets folder]"""
import glob, hashlib, http.server, json, os, re, shutil, subprocess, sys, threading, time, urllib.request, zipfile

DIST, PICS = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2])
ASSETS = os.path.abspath(sys.argv[3]) if len(sys.argv) > 3 else None
WIN = os.name == 'nt'
GAME = '26.4.1'
# A space and an accent on purpose: plenty of people have a Windows user folder like that.
WORK = os.path.join(os.environ.get('RUNNER_TEMP', '/tmp'), 'Zoé test')
MC, HOME = os.path.join(WORK, '.minecraft'), os.path.join(WORK, 'OXYGEN')
NATIVE = 'mbcs' if WIN else 'utf-8'
os.makedirs(PICS, exist_ok=True)
os.makedirs(os.path.join(MC, 'mods'), exist_ok=True)
sys.stdout.reconfigure(encoding='utf-8', errors='replace', line_buffering=True)


def part(name):
    print(f'\n===== {name}', flush=True)


def fail(why):
    print('FAILED: ' + why, flush=True)
    kill()
    sys.exit(1)


# ---------------------------------------------------------------- starting a version like the Minecraft Launcher does

def get(url, path, sha1=None):
    if os.path.exists(path) and (sha1 is None or hashlib.sha1(open(path, 'rb').read()).hexdigest() == sha1):
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    for n in range(4):
        try:
            data = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'oxygen-tests'}), timeout=60).read()
            break
        except OSError:
            if n == 3:
                raise
            time.sleep(3)
    if sha1 and hashlib.sha1(data).hexdigest() != sha1:
        fail('damaged: ' + url)
    with open(path, 'wb') as f:
        f.write(data)
    return path


def allowed(rules):
    ok = not rules
    for r in rules or []:
        if 'features' not in r and r.get('os', {}).get('name') in (None, 'windows' if WIN else 'linux') and r.get('os', {}).get('arch') in (None, 'x86_64'):
            ok = r['action'] == 'allow'
    return ok


def few_assets(index):
    """Every asset but sounds and translations, which would be hundreds of megabytes."""
    folder = os.path.join(WORK, 'assets')
    full = json.load(open(get(index['url'], os.path.join(folder, 'full.json'), index['sha1']), encoding='utf-8'))
    keep = {k: v for k, v in full['objects'].items() if not re.search(r'/sounds/|/lang/', k)}
    os.makedirs(os.path.join(folder, 'indexes'), exist_ok=True)
    json.dump({'objects': keep}, open(os.path.join(folder, 'indexes', 'few.json'), 'w'))
    for v in keep.values():
        h = v['hash']
        get(f'https://resources.download.minecraft.net/{h[:2]}/{h}', os.path.join(folder, 'objects', h[:2], h), h)
    return folder, 'few'


def command(vid, extra=()):
    own = json.load(open(os.path.join(MC, 'versions', vid, vid + '.json'), encoding='utf-8'))
    base = own['inheritsFrom']
    manifest = json.load(open(get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', os.path.join(WORK, 'manifest.json')), encoding='utf-8'))
    entry = next(v for v in manifest['versions'] if v['id'] == base)
    game = json.load(open(get(entry['url'], os.path.join(MC, 'versions', base, base + '.json'), entry['sha1']), encoding='utf-8'))
    cp, seen = [], set()
    for lib in own['libraries'] + game['libraries']:
        if not allowed(lib.get('rules')):
            continue
        p = lib['name'].split(':')
        key = (p[0], p[1], p[3] if len(p) > 3 else '')
        if key in seen:
            continue
        seen.add(key)
        art = lib.get('downloads', {}).get('artifact')
        rel = art['path'] if art else f"{p[0].replace('.', '/')}/{p[1]}/{p[2]}/{p[1]}-{p[2]}{'-' + p[3] if len(p) > 3 else ''}.jar"
        cp.append(get(art['url'] if art else lib['url'] + rel, os.path.join(MC, 'libraries', *rel.split('/')), art and art['sha1']))
    c = game['downloads']['client']
    cp.append(get(c['url'], os.path.join(MC, 'versions', base, base + '.jar'), c['sha1']))
    if ASSETS:
        assets, index = ASSETS, next(f[:-5] for f in sorted(os.listdir(os.path.join(ASSETS, 'indexes'))) if f.endswith('.json') and base in f)
    else:
        assets, index = few_assets(game['assetIndex'])
    jvm = [a for a in own['arguments']['jvm'] if isinstance(a, str)]
    print(len(cp), 'libraries, assets', index)
    return ['java', *extra, *jvm, '-Drenderpearl.vulkan.allowcpudevice=true', '-Doxygen.clicks=true', '-Xmx3G', '-cp', os.pathsep.join(cp), own['mainClass'],
            '--username', 'Player0', '--version', vid, '--gameDir', MC, '--assetsDir', assets, '--assetIndex', index, '--uuid', '0' * 32, '--accessToken', '0',
            '--userType', 'legacy', '--versionType', 'release', '--width', '854' if WIN else '1280', '--height', '480' if WIN else '720']


def run(name, cmd, secs):
    log = os.path.join(PICS, name + '.log')
    with open(log, 'wb') as f:
        p = subprocess.Popen(cmd, cwd=MC, stdout=f, stderr=subprocess.STDOUT)
        try:
            code = p.wait(secs)
        except subprocess.TimeoutExpired:
            code = 'too slow'
            stacks(p.pid, name)
            p.kill()
    text = open(log, encoding='utf-8', errors='replace').read()
    print('\n'.join(l[:220] for l in text.splitlines() if 'OXYGEN' in l or 'oxygen' in l.lower() and 'ERROR' in l)[-3000:])
    if code != 0:
        print(text[-5000:])
        fail(f'{name}: {code}')


def stacks(pid, name):
    try:
        out = subprocess.run(['jstack', str(pid)], capture_output=True, timeout=30).stdout.decode('utf-8', 'replace')
        open(os.path.join(PICS, name + '-stacks.txt'), 'w', encoding='utf-8').write(out)
        return out
    except Exception as e:
        print('no stacks:', e)
        return ''


# ---------------------------------------------------------------- a real window, real clicks

class Window:
    """The game's window. Places are given on the game's own 427 x 240 grid."""

    def __init__(self):
        self.id = None
        if WIN:
            import ctypes
            from ctypes import wintypes
            self.c, self.t, self.u = ctypes, wintypes, ctypes.windll.user32
            self.u.SetProcessDPIAware()

    def find(self):
        if WIN:
            found = []

            def look(h, _):
                n = self.c.create_unicode_buffer(300)
                self.u.GetWindowTextW(h, n, 300)
                if self.u.IsWindowVisible(h) and n.value.startswith('Minecraft'):
                    found.append(h)
                return True
            self.u.EnumWindows(self.c.WINFUNCTYPE(self.c.c_bool, self.t.HWND, self.t.LPARAM)(look), 0)
            self.id = found[0] if found else None
        else:
            self.id = None
            for l in self.sh('xwininfo', '-root', '-tree').splitlines():
                m = re.match(r'\s+(0x[0-9a-f]+) .*?(\d+)x(\d+)\+', l)
                if m and int(m[2]) >= 800 and self.id is None:
                    self.id, self.w, self.h = m[1], int(m[2]), int(m[3])
        if self.id is None:
            return False
        if WIN:
            r, p = self.t.RECT(), self.t.POINT(0, 0)
            self.u.GetClientRect(self.id, self.c.byref(r))
            self.u.ClientToScreen(self.id, self.c.byref(p))
            self.x, self.y, self.w, self.h = p.x, p.y, r.right, r.bottom
            if self.u.GetForegroundWindow() != self.id:
                self.u.keybd_event(0x12, 0, 0, 0)
                self.u.SetForegroundWindow(self.id)
                self.u.keybd_event(0x12, 0, 2, 0)
        else:
            self.sh('xdotool', 'windowfocus', self.id)
        time.sleep(0.5)
        return True

    @staticmethod
    def sh(*a):
        return subprocess.run(a, capture_output=True, text=True, timeout=30).stdout.strip()

    def move(self, x, y):
        px, py = round(x * self.w / 426.7), round(y * self.h / 240)
        if WIN:
            self.u.SetCursorPos(self.x + px, self.y + py)
        else:
            self.sh('xdotool', 'mousemove', '--window', self.id, str(px), str(py))
        time.sleep(0.5)

    def click(self, x, y):
        self.move(x, y)
        if WIN:
            self.u.mouse_event(2, 0, 0, 0, 0)
            time.sleep(0.06)
            self.u.mouse_event(4, 0, 0, 0, 0)
        else:
            self.sh('xdotool', 'click', '1')

    def escape(self):
        if WIN:
            self.u.keybd_event(0x1B, 1, 0, 0)
            time.sleep(0.06)
            self.u.keybd_event(0x1B, 1, 2, 0)
        else:
            self.sh('xdotool', 'key', 'Escape')

    def picture(self, name):
        to = os.path.join(PICS, f'hand-{name}.png')
        if WIN:
            from PIL import ImageGrab
            ImageGrab.grab((self.x, self.y, self.x + self.w, self.y + self.h), all_screens=True).save(to)
        else:
            self.sh('import', '-window', self.id or 'root', to)


running = []


def kill():
    for p in running:
        if p.poll() is None:
            p.kill()
            p.wait()
    running.clear()


class Game:
    def __init__(self, name, cmd):
        self.name, self.log, self.win = name, os.path.join(PICS, name + '.log'), Window()
        self.p = subprocess.Popen(cmd, cwd=MC, stdout=open(self.log, 'wb'), stderr=subprocess.STDOUT)
        running.append(self.p)

    def text(self):
        return open(self.log, encoding='utf-8', errors='replace').read()

    def wait(self, what, secs):
        end = time.time() + secs
        while time.time() < end:
            if re.search(what, self.text()):
                return
            if self.p.poll() is not None:
                print(self.text()[-4000:])
                fail(f'{self.name}: the game closed early ({self.p.returncode})')
            time.sleep(1)
        print(self.text()[-3000:])
        self.win.find()
        self.win.picture(self.name + '-stuck')
        stacks(self.p.pid, self.name)
        fail(f'{self.name}: never saw "{what}"')

    def clicks(self):
        return len(re.findall('OXYGEN click', self.text()))


# ---------------------------------------------------------------- the chain

part('Setting up with the launcher')


class Files(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a):
        super().__init__(*a, directory=DIST)

    def log_message(self, *a):
        pass


server = http.server.ThreadingHTTPServer(('127.0.0.1', 8098), Files)
threading.Thread(target=server.serve_forever, daemon=True).start()
with zipfile.ZipFile(os.path.join(MC, 'mods', 'decoy.jar'), 'w') as z:  # the player's own mods folder must stay out of it
    z.writestr('fabric.mod.json', '{"schemaVersion":1,"id":"decoy","version":"1"}')
json.dump({'profiles': {'mine': {'name': 'My own', 'type': 'latest-release', 'lastVersionId': 'latest-release'}}, 'settings': {'crashAssistance': True}, 'version': 4},
          open(os.path.join(MC, 'launcher_profiles.json'), 'w'))
for v in (GAME, '1.21.11', '1.8.9'):
    r = subprocess.run(['java', '-Doxygen.home=' + HOME, '-Doxygen.minecraft=' + MC, '-Doxygen.release=http://localhost:8098/', '-Doxygen.noupdate=true',
                        '-jar', os.path.join(DIST, 'oxygen-launcher.jar'), '--prepare', v], capture_output=True, text=True, errors='replace')
    print(v, '->', r.stdout.strip().splitlines()[-1] if r.stdout.strip() else '', r.stderr[-2000:])
    if r.returncode:
        fail('the launcher could not set up ' + v)
    for m in sorted(glob.glob(os.path.join(glob.escape(MC), 'oxygen', v, 'mods', '*'))):
        print('    ', os.path.basename(m))
have = json.load(open(os.path.join(MC, 'launcher_profiles.json'), encoding='utf-8'))
print(list(have['profiles']), have['settings'])
if 'mine' not in have['profiles'] or not have['settings'].get('crashAssistance') or have['profiles']['oxygen-' + GAME]['lastVersionId'] != 'oxygen-' + GAME:
    fail('the Minecraft Launcher list is wrong')

part('Making a modded world')
mods, dry = os.path.join(MC, 'oxygen', GAME, 'mods'), os.path.join(WORK, 'command.txt')
tests = [shutil.copy(j, mods) for j in glob.glob(os.path.join(glob.escape(DIST), 'test', '*.jar'))]
run('make', command('oxygen-' + GAME, ['-Dfabric.client.gametest', '-Doxygen.test=make', '-Doxygen.dryrun=' + dry]), 420)
for p in glob.glob(os.path.join(glob.escape(MC), 'screenshots', '*.png')):
    shutil.copy(p, PICS)

part("Restarting into it with OXYGEN's own command")
start = os.path.join(MC, 'oxygen-worlds', '.start.txt')


def edit(f):
    lines = f(open(start, encoding=NATIVE).read().splitlines())
    open(start, 'w', encoding=NATIVE, newline='\n').write('\n'.join(lines) + '\n')


edit(lambda l: [x.replace('oxygen.test=make', 'oxygen.test=inside') for x in l if 'oxygen.dryrun' not in x])
print(open(start, encoding=NATIVE).read()[:1500])
again = open(dry, encoding='utf-8').read().splitlines()
run('inside', again, 420)
for p in glob.glob(os.path.join(glob.escape(MC), 'oxygen-worlds', '*', 'screenshots', '*.png')):
    shutil.copy(p, PICS)

part('Playing by hand')
for t in tests:
    os.remove(t)
edit(lambda l: [x for x in l if 'fabric.client.gametest' not in x and 'oxygen.test' not in x])
g = Game('world', again)
g.wait('joined the game', 240)
time.sleep(15)
g.win.find() or fail('no window')
g.win.picture('world')
if 'Saving and pausing' not in g.text():
    g.win.escape()
time.sleep(3)
g.win.picture('pause')
before = g.clicks()
g.win.click(160, 150)
time.sleep(2)
g.win.picture('options')
print('one click arrived as', g.clicks() - before)
g.win.escape()
time.sleep(1)
if g.clicks() - before > 1:
    g.win.escape()  # one screen too deep
    time.sleep(1)
g.win.click(213, 174)
g.wait('Stopping (singleplayer )?server', 30)
time.sleep(25)
g.win.find()
g.win.picture('left')
now = stacks(g.p.pid, 'after-leaving')
if '"Render thread"' not in now or '"Server thread"' in now or '.disconnect' in now:
    fail('leaving the world never finished')
print('left the world, back at the title')
kill()

g = Game('title', command('oxygen-' + GAME))
g.wait('Sound engine started|Error starting SoundSystem|Created: .*atlas', 240)
time.sleep(16)
g.win.find() or fail('no window')
g.win.move(213, 90)
g.win.picture('title')
g.win.click(213, 160)
time.sleep(2)
g.win.picture('client')
kill()
print('\nall fine')
