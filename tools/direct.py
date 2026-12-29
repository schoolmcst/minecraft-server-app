#!/usr/bin/env python3
"""Tests only. OXYGEN starts the game by itself, without the Minecraft Launcher: once in its window with real clicks, then
several versions from the command line. The sign-in servers are the stand-ins from signin.py; everything else is the real thing.
      direct.py <folder with the release> <folder for pictures> [versions...]"""
import glob, http.server, json, os, re, shutil, subprocess, sys, threading, time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import runtime, signin
from window import Window

DIST, PICS = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2])
WANTED = sys.argv[3:] or ['26.4.1', '1.21.11', '1.12.2', '1.8.9']
WIN = os.name == 'nt'
# A space and an accent, like many user names. (On Linux, 1.14 to 1.18 can't start from such a folder, whoever starts them.)
WORK = os.path.join(os.environ.get('RUNNER_TEMP', '/tmp'), 'Zoé direct' if WIN else 'Zoe direct')
MC, HOME = os.path.join(WORK, '.minecraft'), os.path.join(WORK, 'OXYGEN')
os.makedirs(PICS, exist_ok=True)
sys.stdout.reconfigure(encoding='utf-8', errors='replace', line_buffering=True)
started = []
TOLD = os.path.join(WORK, 'told.txt')


def fail(why):
    print('FAILED: ' + why, flush=True)
    for p in started:
        if p.poll() is None:
            p.kill()
    sys.exit(1)


class Files(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a):
        super().__init__(*a, directory=DIST)

    def log_message(self, *a):
        pass


threading.Thread(target=http.server.ThreadingHTTPServer(('127.0.0.1', 8096), Files).serve_forever, daemon=True).start()
signin.start(8097)

# The graphics driver of these tests has to be next to the game's Java, so it goes where OXYGEN is going to put that.
if WIN:
    beside = os.path.dirname(shutil.which('java'))
    for part, l in json.loads(runtime.get(runtime.ALL))['windows-x64'].items():
        for e in l[:1]:
            to = os.path.join(HOME, 'runtime', part + '-' + e['manifest']['sha1'][:10], 'bin')
            os.makedirs(to, exist_ok=True)
            for f in ('opengl32.dll', 'libgallium_wgl.dll'):
                shutil.copy(os.path.join(beside, f), to)

common = ['java', '-Dstdout.encoding=UTF-8', '-Dstderr.encoding=UTF-8', '-Doxygen.home=' + HOME, '-Doxygen.minecraft=' + MC, '-Doxygen.release=http://localhost:8096/', '-Doxygen.noupdate=true',
          '-Doxygen.args=-Drenderpearl.vulkan.allowcpudevice=true -Doxygen.clicks=true', *signin.settings(8097)]
jar = ['-jar', os.path.join(DIST, 'oxygen-launcher.jar')]


def games():
    """Every running game: process number and command line."""
    if WIN:
        out = subprocess.run(['powershell', '-NoProfile', '-Command', "Get-CimInstance Win32_Process -Filter \"Name like 'java%'\" | ForEach-Object { \"$($_.ProcessId) $($_.CommandLine)\" }"],
                             capture_output=True, text=True, errors='replace').stdout
    else:
        out = subprocess.run(['ps', '-eww', '-o', 'pid=,args='], capture_output=True, text=True).stdout
    return [(int(l.split()[0]), l) for l in out.splitlines() if '--accessToken' in l or re.search('Player0 (token:)?game-token', l)]


def stop(pid):
    subprocess.run(['taskkill', '/F', '/PID', str(pid)] if WIN else ['kill', '-9', str(pid)], capture_output=True)


def screen(name):
    to = os.path.join(PICS, f'direct-{name}.png')
    if WIN:
        from PIL import ImageGrab
        ImageGrab.grab().save(to)
    else:
        subprocess.run(['import', '-window', 'root', to])


def by_hand():
    """The way a player does it: Play, sign in, and the game is there while OXYGEN and the Minecraft Launcher are not."""
    print('\n===== With real clicks')
    log = open(os.path.join(PICS, 'direct-window.log'), 'wb')
    p = subprocess.Popen(common + ['-Doxygen.fewassets=.*(/sounds/|/lang/).*', '-Doxygen.tell=' + TOLD, '-Doxygen.stay=12'] + jar, stdout=log, stderr=subprocess.STDOUT)
    started.append(p)
    w = Window(p.pid, PICS, 'OXYGEN', None)
    end = time.time() + 60
    while time.time() < end and not w.find():
        time.sleep(1)
    w.id or fail('no OXYGEN window')
    time.sleep(8)
    w.press(TOLD, 'Change version')  # the page with all versions, and back
    w.told(TOLD)
    screen('versions')
    w.escape()
    time.sleep(1)
    screen('window')
    w.press(TOLD, 'Play')
    time.sleep(3)
    screen('code')
    end = time.time() + 400
    while time.time() < end and not games():
        if p.poll() is not None:
            fail(f'the launcher ended with {p.returncode}')
        time.sleep(3)
    found = games() or fail('no game')
    print('game', found[0][0], 'started by', p.pid, re.sub(r'(-cp|--class-path) "?[^"]*"?', r'\1 …', found[0][1])[:1500])
    end = time.time() + 330  # it stays in the background for a while to see whether the game survives
    while time.time() < end and p.poll() is None:
        time.sleep(1)
    print('the launcher ended with', p.poll(), 'and the game', 'goes on' if games() else 'is gone')
    if p.poll() != 0 or not games():
        screen('window-stuck')
        fail('the launcher should be gone and the game should be there')
    time.sleep(25)
    screen('window-game')
    for pid, _ in games():
        stop(pid)
    kept = open(os.path.join(HOME, 'account'), 'rb').read()
    print('the kept sign-in:', kept[:4], len(kept), 'bytes')
    if WIN and (kept[:4] != b'OXY\x01' or b'token' in kept):
        fail('the sign-in is not locked')
    if b'game-token' in open(log.name, 'rb').read():
        fail('the token is in the log')


def version(v):
    print(f'\n===== {v}')
    log = os.path.join(PICS, f'direct-{v}.log')
    if os.path.exists(os.path.join(MC, 'options.txt')):
        os.remove(os.path.join(MC, 'options.txt'))  # versions before 1.6 can't read what newer ones write there
    few = ['-Doxygen.fewassets=.*(sounds?3?/|/lang/).*'] if v not in ('26.4.1', '1.5.2') else []
    start = time.time()
    p = subprocess.Popen(common + few + jar + ['--play', v], stdout=open(log, 'wb'), stderr=subprocess.STDOUT)
    started.append(p)
    while p.poll() is None and not games() and time.time() - start < 500:
        time.sleep(2)
    print(f'{time.time() - start:.0f} s until the game started')
    if p.poll() is None:
        try:
            p.wait(75 if v.startswith('26') else 45)
        except subprocess.TimeoutExpired:
            pass
    alive = p.poll() is None and bool(games())
    screen(v)
    for pid, _ in games():
        stop(pid)
    try:
        p.wait(30)
    except subprocess.TimeoutExpired:
        p.kill()
    text = open(log, encoding='utf-8', errors='replace').read()
    keep = [l[:200] for l in text.splitlines() if re.search(r'^ *\d+%|^started|^ended|LWJGL|Backend library|OpenGL|Setting user|Sound engine|Exception|Error|atlas|OXYGEN screen', l)]
    print('\n'.join(keep[:40]))
    if 'game-token' in text:
        fail('the token is in the log')
    if not alive:
        print(text[-3000:])
        return False
    return True


by_hand()
bad = [v for v in WANTED if not version(v)]
for f in glob.glob(os.path.join(glob.escape(MC), 'hs_err*')) + glob.glob(os.path.join(glob.escape(MC), 'crash-reports', '*')):
    shutil.copy(f, PICS)
print(sorted(os.listdir(os.path.join(HOME, 'runtime'))))
if bad:
    fail('did not run: ' + ', '.join(bad))
print('\nall fine')
