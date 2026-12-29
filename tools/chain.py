#!/usr/bin/env python3
"""Tests only. Plays the whole chain the way a player does, on Linux and on Windows:
   the launcher sets versions up, the game starts from the file it wrote, a modded world gets made, the game restarts into it,
   and at the end everything again with real clicks and key presses, without any test tool.
      chain.py <folder with the release and test jars> <folder for pictures> [assets folder]"""
import glob, hashlib, http.server, json, os, re, shutil, struct, subprocess, sys, threading, time, urllib.request, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import runtime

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
        o = r.get('os', {})
        if 'features' not in r and o.get('name') in (None, 'windows' if WIN else 'linux') and o.get('arch') in (None, 'x86_64') and 'max' not in o.get('versionRange', {}):
            ok = r['action'] == 'allow'
    return ok


def given(args):
    """Start settings from a version file, the ones that count on this computer."""
    out = []
    for a in args:
        if isinstance(a, str):
            out.append(a)
        elif allowed(a.get('rules')):
            out += [a['value']] if isinstance(a['value'], str) else a['value']
    return out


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


def java_of(component):
    """The program that starts the game: the Java which the Minecraft Launcher itself uses for this version."""
    folder = os.path.join(WORK, 'runtime', component)
    path = os.path.join(folder, 'bin', 'java.exe' if WIN else 'java')
    if not os.path.exists(path):
        print('Java of the Minecraft Launcher:', component, runtime.fetch(folder, component))
        beside = os.path.dirname(shutil.which('java'))
        for f in ('opengl32.dll', 'libgallium_wgl.dll'):  # the graphics driver of these tests has to be next to it
            if WIN and os.path.exists(os.path.join(beside, f)):
                shutil.copy(os.path.join(beside, f), os.path.dirname(path))
        out = subprocess.run([path, '-version'], capture_output=True, text=True).stderr.strip()
        print(out)
    return path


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
    # Everything the Minecraft Launcher would say to Java, in its order: its defaults, the game's own settings, then ours.
    jvm = given(game['arguments'].get('default-user-jvm', [])) + given(game['arguments']['jvm']) + given(own['arguments']['jvm'])
    for d in ('java', 'jna', 'lwjgl', 'netty'):
        os.makedirs(os.path.join(MC, 'bin', 'natives', d), exist_ok=True)
    fill = {'natives_directory': os.path.join(MC, 'bin', 'natives'), 'launcher_name': 'minecraft-launcher', 'launcher_version': '3'}
    jvm = [re.sub(r'\$\{(\w+)\}', lambda m: fill[m[1]], a) for a in jvm if a not in ('-cp', '${classpath}')]
    print(len(cp), 'libraries, assets', index, *(a for a in jvm if a.startswith('-XX')))
    return [java_of(game['javaVersion']['component']), *extra, *jvm, '-Drenderpearl.vulkan.allowcpudevice=true', '-Doxygen.clicks=true', '-Xmx3G', '-cp', os.pathsep.join(cp), own['mainClass'],
            '--username', 'Player0', '--version', vid, '--gameDir', MC, '--assetsDir', assets, '--assetIndex', index, '--uuid', '0' * 32, '--accessToken', '0',
            '--userType', 'legacy', '--versionType', 'release', '--width', '854' if WIN else '1280', '--height', '480' if WIN else '720']


def native_crash(name, folder):
    """When the Java program itself crashed, it leaves a file that says in which library. Returns that line."""
    where = ''
    for f in glob.glob(os.path.join(glob.escape(folder), 'hs_err_pid*.log')):
        t = open(f, encoding='utf-8', errors='replace').read()
        m = re.search(r'# Problematic frame:\s*\n# (.*)', t)
        where = m[1].strip() if m else 'unknown place'
        print(f'{name} crashed in: {where}')
        print('\n'.join(re.findall(r'(?s)(?:Native frames|Java frames).*?\n\n', t))[:3500])
        shutil.move(f, os.path.join(PICS, f'{name}-{os.path.basename(f)}'))
    return where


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
        native_crash(name, MC)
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
    """The game's window. Places are given in the game's own scaled pixels."""

    def __init__(self, pid):
        self.id, self.pid, self.grid = None, pid, (426.7, 240)
        if WIN:
            import ctypes
            from ctypes import wintypes
            self.c, self.t, self.u = ctypes, wintypes, ctypes.windll.user32
            self.u.SetProcessDPIAware()

    def find(self):
        if WIN:
            found = []

            def look(h, _):
                n, pid = self.c.create_unicode_buffer(300), self.t.DWORD()
                self.u.GetWindowTextW(h, n, 300)
                self.u.GetWindowThreadProcessId(h, self.c.byref(pid))
                if self.u.IsWindowVisible(h) and n.value.startswith('Minecraft') and pid.value == self.pid:
                    found.append(h)
                return True
            self.u.EnumWindows(self.c.WINFUNCTYPE(self.c.c_bool, self.t.HWND, self.t.LPARAM)(look), 0)
            self.id = found[0] if found else None
        else:
            self.id = None
            for l in self.sh('xwininfo', '-root', '-tree').splitlines():
                m = re.match(r'\s+(0x[0-9a-f]+) .*?(\d+)x(\d+)\+', l)
                if m and int(m[2]) >= 800 and self.id is None and self.sh('xprop', '-id', m[1], '_NET_WM_PID').endswith(f' {self.pid}'):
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
        px, py = round(x * self.w / self.grid[0]), round(y * self.h / self.grid[1])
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

    def key(self, name):
        if WIN:
            code, scan = {'Escape': (0x1B, 1), 'Shift_R': (0xA1, 0x36)}[name]
            self.u.keybd_event(code, scan, 0, 0)
            time.sleep(0.08)
            self.u.keybd_event(code, scan, 2, 0)
        else:
            self.sh('xdotool', 'key', name)

    def escape(self):
        self.key('Escape')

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
        self.name, self.log = name, os.path.join(PICS, name + '.log')
        self.p = subprocess.Popen(cmd, cwd=MC, stdout=open(self.log, 'wb'), stderr=subprocess.STDOUT)
        self.win = Window(self.p.pid)
        running.append(self.p)

    def text(self):
        return open(self.log, encoding='utf-8', errors='replace').read()

    def wait(self, what, secs):
        end = time.time() + secs
        while time.time() < end:
            if re.search(what, self.text()):
                return
            if self.p.poll() is not None:
                native_crash(self.name, MC)
                print(self.text()[-4000:])
                fail(f'{self.name}: the game closed early ({self.p.returncode})')
            time.sleep(1)
        print(self.text()[-3000:])
        self.win.find()
        self.win.picture(self.name + '-stuck')
        stacks(self.p.pid, self.name)
        fail(f'{self.name}: never saw "{what}"')

    def times(self, what, n, secs):
        end = time.time() + secs
        while time.time() < end:
            if len(re.findall(what, self.text())) >= n:
                return
            time.sleep(1)
        fail(f'{self.name}: saw "{what}" only {len(re.findall(what, self.text()))} times')

    def clicks(self):
        return len(re.findall('OXYGEN click', self.text()))

    def screen(self):
        """Name of the open screen, and its buttons with their places."""
        seen = re.findall(r'OXYGEN screen (\S+)(?: (\d+)x(\d+))?(.*)', self.text())
        if not seen:
            return '', {}
        name, w, h, rest = seen[-1]
        if w:
            self.win.grid = int(w), int(h)
        return name, {m[0].strip(): (int(m[1]), int(m[2])) for m in re.findall(r' \| (.*?) @(-?\d+),(-?\d+)', rest)}

    def press(self, button, secs=30):
        """Clicks a button with the real mouse, once it is there and stays in its place."""
        end, before = time.time() + secs, None
        while time.time() < end:
            now = self.screen()[1].get(button)
            if now and now == before:
                self.win.find() or fail('no window')
                self.win.click(*now)
                print('  clicked', button)
                return
            before = now
            time.sleep(0.7)
        self.win.find()
        self.win.picture(self.name + '-stuck')
        fail(f'{self.name}: no button "{button}" on {self.screen()}')

    def until(self, screen, secs):
        end = time.time() + secs
        while time.time() < end:
            if re.fullmatch(screen, self.screen()[0]):
                return
            if self.p.poll() is not None:
                print(self.text()[-4000:])
                fail(f'{self.name}: the game closed early ({self.p.returncode})')
            time.sleep(0.5)
        self.win.find()
        self.win.picture(self.name + '-stuck')
        print(self.text()[-3000:])
        fail(f'{self.name}: never saw the screen {screen}, still on {self.screen()}')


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
if WIN and ('-XX:+UseZGC' not in open(start, encoding=NATIVE).read() or '--add-exports' not in open(start, encoding=NATIVE).read()):
    fail("the restarted game lost Minecraft's own start settings")
again = open(dry, encoding='utf-8').read().splitlines()
shutil.rmtree(os.path.join(MC, 'bin'))  # the Minecraft Launcher clears its folder for system files away when its game ends
run('inside', again, 420)
if os.path.exists(os.path.join(MC, 'bin')):
    fail('the restarted game still uses the folder of the Minecraft Launcher')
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
g.press('Options...')
time.sleep(2)
g.win.picture('options')
if g.clicks() - before != 1:
    fail(f'one click arrived as {g.clicks() - before}')
g.win.escape()
time.sleep(1)
g.press('Save and Quit to Title')
g.wait('Stopping (singleplayer )?server', 30)
g.until('TitleScreen', 90)
time.sleep(5)
g.win.find()
g.win.picture('left')
now = stacks(g.p.pid, 'after-leaving')
if '"Render thread"' not in now or '"Server thread"' in now or '.disconnect' in now:
    fail('leaving the world never finished')
print('left the world, back at the title')
kill()


part('Joining a server')
# A second game opens a world for others, and OXYGEN joins it from its Servers page.
hosting = os.path.join(WORK, 'host')
shutil.copytree(mods, os.path.join(hosting, 'mods'), dirs_exist_ok=True)
for j in glob.glob(os.path.join(glob.escape(DIST), 'test', '*.jar')):
    shutil.copy(j, os.path.join(hosting, 'mods'))
cmd = command('oxygen-' + GAME, ['-Dfabric.client.gametest', '-Doxygen.test=host', '-Doxygen.stop=' + os.path.join(WORK, 'stop')])
cmd = [c.replace('-Dfabric.modsFolder=' + mods, '-Dfabric.modsFolder=' + os.path.join(hosting, 'mods')) for c in cmd]
if not any(hosting in c for c in cmd):
    fail('the host would use the wrong mods')
cmd[cmd.index('--gameDir') + 1] = hosting
cmd[cmd.index('--username') + 1] = 'Host'
h = Game('host', cmd)
h.wait('OXYGEN: scopes .*', 240)
print(re.search('OXYGEN: scopes .*', h.text())[0])
text = lambda s: struct.pack('>H', len(s)) + s.encode()
with open(os.path.join(MC, 'servers.dat'), 'wb') as f:
    f.write(b'\x0a\0\0\x09' + text('servers') + b'\x0a' + struct.pack('>i', 1) + b'\x08' + text('name') + text("Friend's server") + b'\x08' + text('ip') + text('localhost:25599') + b'\0\0')
settings = os.path.join(MC, 'config', 'oxygen.json')
have = json.load(open(settings, encoding='utf-8')) if os.path.exists(settings) else {}
json.dump({**have, 'f.ping': True, 'f.server': True, 'f.fps': True}, open(settings, 'w', encoding='utf-8'))

g = Game('guest', command('oxygen-' + GAME))
g.until('TitleScreen', 240)
time.sleep(4)
g.win.find() or fail('no window')
g.win.picture('title')
g.press('el:Cl')
g.until('ClientMenu', 10)
time.sleep(1)
g.win.picture('client')
g.win.escape()
g.press('el:Mp')
g.until('ServersScreen', 10)
time.sleep(5)
g.win.picture('servers')
g.press('join0')
g.until('Notice', 10)
time.sleep(3)
g.win.picture('notice')
g.press('Do not show this screen again')
g.press('Proceed')
h.times('Player0 joined the game', 1, 60)
g.until('none', 60)
time.sleep(8)
g.win.find()
g.win.picture('joined')


def leave(n):
    g.win.find()
    g.win.escape()
    time.sleep(2)
    g.press('Disconnect')
    h.times('Player0 left the game', n, 30)
    g.until('ServersScreen', 30)
    time.sleep(3)


leave(1)
g.win.picture('after-server')
g.press('full')
g.until('JoinMultiplayerScreen', 10)
g.press('Back')
g.until('ServersScreen', 10)
g.press('back')
g.until('TitleScreen', 10)
time.sleep(3)
g.win.picture('jump-back')
g.press('resume')
h.times('Player0 joined the game', 2, 60)
g.until('none', 60)
time.sleep(3)
leave(2)
g.press('back')
g.until('TitleScreen', 10)
print('joined from the Servers page and from the card, and left again')

g.press('el:Sp')
g.press('Create New World', 60)
g.wait('Player0 joined the game', 240)
g.until('none', 60)
time.sleep(12)
g.win.find()
if g.screen()[0] == 'none':
    g.win.key('Shift_R')
g.until('ClientMenu|PauseScreen', 10)
if g.screen()[0] == 'PauseScreen':
    g.press('Client')
g.until('ClientMenu', 10)
time.sleep(1)
g.win.picture('menu-in-world')
g.press('navservers')
g.until('ServersScreen', 10)
g.press('join0')
h.times('Player0 joined the game', 3, 90)
g.until('none', 60)
time.sleep(5)
g.win.picture('switched')
if not re.search('Saving worlds', g.text()):
    fail('the world was not saved before joining')
print('went from a world of their own straight to a server')
open(os.path.join(WORK, 'stop'), 'w').close()
kill()
print('\nall fine')
