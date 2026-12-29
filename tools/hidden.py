#!/usr/bin/env python3
"""Tests only, on Windows. OXYGEN starts the game through the Minecraft Launcher while that stays out of sight.
Nobody is signed in on a test machine, so this has two parts:
   1. a page in Chromium that is built like the Minecraft Launcher of somebody who is signed in, with real clicks in OXYGEN;
   2. the real Minecraft Launcher, where OXYGEN has to notice that it needs a sign-in and bring the window back.
      hidden.py <folder with the release> <folder for pictures> [OXYGEN.exe]
With OXYGEN.exe it is the installed program, which has to fetch and run the new launcher first, like on a player's PC."""
import ctypes, glob, http.server, json, os, re, subprocess, sys, threading, time, urllib.request, zipfile
from ctypes import wintypes

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from window import Window

DIST, PICS = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2])
EXE = sys.argv[3] if len(sys.argv) > 3 else None
WORK = os.path.join(os.environ['RUNNER_TEMP'], 'Zoé hidden')
MC, HOME = os.path.join(WORK, '.minecraft'), os.path.join(WORK, 'OXYGEN')
os.makedirs(PICS, exist_ok=True)
os.makedirs(MC, exist_ok=True)
sys.stdout.reconfigure(encoding='utf-8', errors='replace', line_buffering=True)
user = ctypes.windll.user32
user.GetWindowLongPtrW.restype = ctypes.c_ssize_t
started = []

PAGE = '''<!doctype html><title>Minecraft Launcher</title><style>body{margin:0;background:#222;color:#fff;font:15px sans-serif}
#side{position:absolute;left:0;top:0;width:150px}#side button{display:block;width:150px;height:44px}#top{position:absolute;left:160px;top:10px}
#entry{position:absolute;left:160px;top:430px;width:230px;height:40px}#play{position:absolute;left:480px;top:426px;width:190px;height:46px;background:#3c8527;color:#fff}
#more{position:absolute;left:700px;top:426px;width:28px;height:46px}#ask{position:fixed;background:#444;left:200px;top:100px;width:400px;height:200px;margin:0;padding:0;border:0}#ask button{position:absolute;left:20px;top:140px;width:100px;height:34px}</style>
<button aria-haspopup="menu" aria-expanded="false" style="position:absolute;top:640px">Account Settings</button>
<div id="side" role="tablist"><button role="tab" id="home" aria-selected="true">HOME</button><button role="tab" id="java" aria-selected="false">MINECRAFT: JAVA EDITION</button>
<button role="tab" aria-selected="false">MINECRAFT: BEDROCK EDITION</button><button role="tab" aria-selected="false">SETTINGS</button></div><div id="page"><p>News</p><button>Read more</button></div>
<div id="ask" style="display:none"><p>Only here to be answered by a person.</p><label><input type="checkbox">Nicht mehr warnen</label><button>Play</button></div>
<script>
const say = w => fetch('/pressed?' + w), page = document.getElementById('page');
document.getElementById('java').onclick = e => { say('java'); home.setAttribute('aria-selected', false); java.setAttribute('aria-selected', true);
  page.innerHTML = '<div id="top" role="tablist"><button role="tab" aria-selected="true">Play</button><button role="tab" aria-selected="false">Installations</button><button role="tab" aria-selected="false">Skins</button></div>'
    + '<button id="entry" aria-expanded="false" aria-pressed="false">ENTRY</button><button id="play">SPIELEN</button><button id="more">+</button>';
  document.getElementById('play').onclick = x => { say('play'); x.target.disabled = true; x.target.textContent = 'WIRD VORBEREITET'; if (ASK) { document.getElementById('ask').style.display = 'block'; x.target.disabled = false; x.target.textContent = 'SPIELEN'; } } };
document.querySelector('#ask button').onclick = e => { say('answer'); document.getElementById('ask').style.display = 'none'; };
</script>'''
GAME = '''import java.awt.*; import javax.swing.*;
public class Pretend { public static void main(String[] a) throws Exception { if (a.length > 1) { java.nio.file.Path f = java.nio.file.Path.of(a[1], "crash-reports"); java.nio.file.Files.createDirectories(f); java.nio.file.Files.writeString(f.resolve("crash-1-client.txt"), a[2]); }
  if (a.length > 0) { Thread.sleep(3000); System.exit(1); } SwingUtilities.invokeLater(() -> { JFrame f = new JFrame("Minecraft* 26.4.1"); f.setSize(854, 480); f.getContentPane().setBackground(new Color(0x2a6)); f.setDefaultCloseOperation(3); f.setVisible(true); }); } }'''
pressed, asked, ask, crash = [], [], False, []
TOLD = os.path.join(WORK, 'told.txt')


def fail(why):
    print('FAILED: ' + why, flush=True)
    screen('failed')
    for p in started:
        if p.poll() is None:
            p.kill()
    sys.exit(1)


def diary():
    f = os.path.join(HOME, 'last-start.txt')
    print(open(f, encoding='utf-8').read()[:6000] if os.path.exists(f) else 'no last-start.txt')


class Stand(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a):
        super().__init__(*a, directory=DIST)

    def log_message(self, *a):
        pass

    def do_GET(self):
        asked.append(self.path)
        if self.path == '/launcher':
            b = PAGE.replace('ENTRY', 'OXYGEN 26.4.1 oxygen-26.4.1').replace('ASK', str(ask).lower()).encode()
            self.send_response(200)
            self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Content-Length', str(len(b)))
            self.end_headers()
            self.wfile.write(b)
        elif self.path.startswith('/pressed?'):
            pressed.append((round(time.time() - began, 1), self.path[9:]))
            if self.path.endswith('play') and not ask or self.path.endswith('answer'):
                threading.Timer(4, lambda: started.append(subprocess.Popen(['javaw', '-cp', WORK, 'Pretend'] + crash))).start()
            self.send_response(204)
            self.end_headers()
        else:
            super().do_GET()


def windows(start):
    """Windows that are open: number, title, kind, and whether they can be seen."""
    out = []

    def look(h, _):
        n, k = ctypes.create_unicode_buffer(300), ctypes.create_unicode_buffer(300)
        user.GetWindowTextW(h, n, 300)
        user.GetClassNameW(h, k, 300)
        if user.IsWindowVisible(h) and n.value.startswith(start):
            clear = bool(user.GetWindowLongPtrW(wintypes.HWND(h), -20) & 0x80000)
            alpha = ctypes.c_ubyte(255)
            if clear:
                user.GetLayeredWindowAttributes(wintypes.HWND(h), None, ctypes.byref(alpha), None)
            out.append((h, n.value, k.value, alpha.value > 0))
        return True
    user.EnumWindows(ctypes.WINFUNCTYPE(ctypes.c_bool, wintypes.HWND, wintypes.LPARAM)(look), 0)
    return out


def front():
    n = ctypes.create_unicode_buffer(300)
    user.GetWindowTextW(user.GetForegroundWindow(), n, 300)
    return n.value


def screen(name):
    from PIL import ImageGrab
    ImageGrab.grab().save(os.path.join(PICS, f'hidden-{name}.png'))


def oxygen(name, extra):
    """Opens OXYGEN and presses its Play button with the real mouse."""
    global began, w
    json.dump({'profiles': {}, 'settings': {}, 'version': 6}, open(os.path.join(MC, 'launcher_profiles.json'), 'w'))
    say = ['-Doxygen.home=' + HOME, '-Doxygen.minecraft=' + MC, '-Doxygen.release=http://localhost:8095/', '-Doxygen.tell=' + TOLD, '-Doxygen.stay=12', *extra]
    if os.path.exists(TOLD):
        os.remove(TOLD)
    if EXE:
        cmd, env = [EXE], {**os.environ, 'JAVA_TOOL_OPTIONS': ' '.join('"' + x + '"' for x in say)}
    else:
        cmd, env = ['java', *say, '-Doxygen.noupdate=true', '-jar', os.path.join(DIST, 'oxygen-launcher.jar')], None
    p = subprocess.Popen(cmd, env=env, stdout=open(os.path.join(PICS, f'hidden-{name}.log'), 'wb'), stderr=subprocess.STDOUT)
    started.append(p)
    w = Window(None if EXE else p.pid, PICS, 'OXYGEN', None)  # the installed program runs in a second process of its own
    end = time.time() + 60
    while time.time() < end and not w.find():
        time.sleep(1)
    w.id or fail('no OXYGEN window')
    time.sleep(8)
    w.find()
    if name == 'stand':  # once by hand: every kind, the page with all versions, and back to the first one with OXYGEN
        for kind in ('Vanilla', 'Fabric', 'Forge', 'NeoForge'):
            w.press(TOLD, kind)
        time.sleep(1)
        screen('neoforge')
        w.press(TOLD, 'Change version')
        w.told(TOLD)
        screen('versions')
        w.press(TOLD, 'OXYGEN')
        time.sleep(1)
        screen('versions-oxygen')
        w.press(TOLD, 'tile 26.4.1')
        time.sleep(1)
        screen('chosen')
    if 'Play' not in [n[0] for n in w.told(TOLD)]:
        fail('no Play button')
    began = time.time()
    w.press(TOLD, 'Play')
    return p


def log(name):
    print('asked for', asked)
    asked.clear()
    if EXE:
        print('launcher in use:', [f for f in os.listdir(os.path.join(HOME, 'launcher'))] if os.path.isdir(os.path.join(HOME, 'launcher')) else 'only the installed one')
    print(open(os.path.join(PICS, f'hidden-{name}.log'), encoding='utf-8', errors='replace').read()[-2500:])


# The stand-in's window is of the same kind as Edge's, and the test before this one leaves Edge open.
subprocess.run(['taskkill', '/F', '/IM', 'msedge.exe'], capture_output=True)
threading.Thread(target=http.server.ThreadingHTTPServer(('127.0.0.1', 8095), Stand).serve_forever, daemon=True).start()
open(os.path.join(WORK, 'Pretend.java'), 'w').write(GAME)
subprocess.run(['javac', '-d', WORK, os.path.join(WORK, 'Pretend.java')], check=True)
# The same Chromium as in the Minecraft Launcher (127). Newer ones, Edge too, don't let this kind of press through.
chrome = glob.glob(os.path.join(glob.escape(os.environ['LOCALAPPDATA']), 'ms-playwright', 'chromium-*', 'chrome-win*', 'chrome.exe'))[0]
stand = ['-Doxygen.window=Chrome_WidgetWin_1', '-Doxygen.opener=' + '|'.join([chrome, '--app=http://localhost:8095/launcher', '--user-data-dir=' + os.path.join(WORK, 'chrome'), '--no-first-run', '--no-default-browser-check', '--no-sandbox', '--window-size=1100,740', '--enable-logging', '--log-file=' + os.path.join(PICS, 'chrome.txt')])]

print('===== A launcher with somebody signed in')
p = oxygen('stand', stand)
seen, shown, end = 0, 0, time.time() + 220  # it stays in the background for a while to see whether the game survives
while time.time() < end and p.poll() is None:
    for x in windows('Minecraft Launcher'):
        seen += 1
        shown += x[3]
    if len(pressed) == 1 and not os.path.exists(os.path.join(PICS, 'hidden-stand.png')):
        screen('stand')
    time.sleep(0.05)
time.sleep(2)
screen('stand-after')
print('pressed', pressed, '- looked at its window', seen, 'times, it could be seen', shown, 'times')
print('OXYGEN ended with', p.poll(), '- open now:', [w[1:] for w in windows('Minecraft')], '- in front:', front())
diary()
log('stand')
if [x[1] for x in pressed] != ['java', 'play'] or p.poll() != 0 or [w[1] for w in windows('Minecraft')] != ['Minecraft* 26.4.1'] or front() != 'Minecraft* 26.4.1':
    fail('it did not go like that')
if shown > 3:
    fail('the window was there to see')
for x in started:
    if x.poll() is None:
        x.kill()

print('\n===== A launcher with a question')
pressed.clear()
ask = True
time.sleep(2)
p = oxygen('question', stand)
end = time.time() + 60
while time.time() < end and (time.time() - began < 6 or not any(w[3] for w in windows('Minecraft Launcher'))):
    time.sleep(0.2)
time.sleep(2)
screen('question')
log('question')
print('open now:', [w[1:] for w in windows('Minecraft')], '- in front:', front())
if not any(w[3] for w in windows('Minecraft Launcher')) or front() != 'Minecraft Launcher':
    fail('the question was not shown')
user.FindWindowExW.restype = wintypes.HWND  # the player answers it with a real click
page = user.FindWindowExW(wintypes.HWND(windows('Minecraft Launcher')[0][0]), None, 'Chrome_RenderWidgetHostHWND', None)
q = wintypes.POINT(270, 257)
user.ClientToScreen(wintypes.HWND(page), ctypes.byref(q))
user.SetCursorPos(q.x, q.y)
time.sleep(0.5)
screen('answer')
user.mouse_event(2, 0, 0, 0, 0)
time.sleep(0.06)
user.mouse_event(4, 0, 0, 0, 0)
end = time.time() + 220
while time.time() < end and p.poll() is None:
    time.sleep(0.2)
time.sleep(1)
print('pressed', pressed, '- OXYGEN ended with', p.poll(), '- open now:', [w[1:] for w in windows('Minecraft')], '- in front:', front())
diary()
if p.poll() != 0 or [w[1] for w in windows('Minecraft')] != ['Minecraft* 26.4.1']:
    fail('it did not go on after the answer')
for x in started:
    if x.poll() is None:
        x.kill()
time.sleep(2)

print('\n===== A game that closes while it is starting')
pressed.clear()
ask, crash = False, ['crash']
p = oxygen('crash', stand)
end = time.time() + 60
while time.time() < end and (time.time() - began < 6 or not any(w[3] for w in windows('Minecraft Launcher'))):
    time.sleep(0.2)
time.sleep(20)
screen('crash')
diary()
log('crash')
print('pressed', pressed, '- open now:', [w[1:] for w in windows('Minecraft')])
if [x[1] for x in pressed] != ['java', 'play'] or p.poll() is not None or not any(w[3] for w in windows('Minecraft Launcher')) or 'closed while it was starting' not in open(os.path.join(HOME, 'last-start.txt'), encoding='utf-8').read():
    fail('nobody would know that the game closed')


def away():
    p.kill()
    subprocess.run(['taskkill', '/F', '/IM', 'OXYGEN.exe'], capture_output=True)
    for x in windows('Minecraft Launcher'):
        user.PostMessageW(wintypes.HWND(x[0]), 0x10, 0, 0)
    time.sleep(3)


away()

print('\n===== A game that crashes because of a mod')
pressed.clear()
broken = os.path.join(MC, 'oxygen', '26.4.1', 'mods', 'broken-1.0.jar')
with zipfile.ZipFile(broken, 'w') as z:
    z.writestr('fabric.mod.json', '{"schemaVersion":1,"id":"broken","name":"Broken Mod","version":"1.0"}')
crash = ['crash', MC, "java.lang.RuntimeException: Could not execute entrypoint stage 'main' due to errors, provided by 'broken' at 'x.Y'!"]
p = oxygen('mod', stand)
end = time.time() + 60
while time.time() < end and (time.time() - began < 6 or 'Switch it off' not in [n[0] for n in w.told(TOLD)]):
    time.sleep(0.5)
screen('mod')
diary()
log('mod')
print('open now:', [x[1:] for x in windows('Minecraft')], w.told(TOLD))
if windows('Minecraft Launcher'):
    fail('the Minecraft Launcher is still there')
w.press(TOLD, 'Switch it off', 5)
time.sleep(1.5)
screen('mod-off')
if os.path.exists(broken) or not os.path.exists(broken + '.disabled'):
    fail('the broken mod was not switched off')
away()

print('\n===== The real Minecraft Launcher, nobody signed in')
urllib.request.urlretrieve('https://launcher.mojang.com/download/MinecraftInstaller.msi', os.path.join(WORK, 'm.msi'))
print('setup ended with', subprocess.run(['msiexec', '/i', os.path.join(WORK, 'm.msi'), '/qn']).returncode)
real = os.path.join(os.environ['ProgramFiles(x86)'], 'Minecraft Launcher', 'MinecraftLauncher.exe')
subprocess.Popen([real])  # it updates itself first
end = time.time() + 120
while time.time() < end and not windows('Minecraft Launcher'):
    time.sleep(1)
time.sleep(10)
subprocess.run(['taskkill', '/F', '/IM', 'MinecraftLauncher.exe'], capture_output=True)
time.sleep(3)
p = oxygen('real', [])
hid, end = False, time.time() + 80
while time.time() < end:
    now = windows('Minecraft Launcher')
    hid |= any(not w[3] for w in now)
    if hid and any(w[3] for w in now):
        break
    time.sleep(0.05)
print('back after', round(time.time() - began, 1), 's')
time.sleep(2)
screen('real')
diary()
log('real')
if not hid or not any(w[3] for w in windows('Minecraft Launcher')):
    fail('the real launcher was not hidden and shown again')
subprocess.run(['taskkill', '/F', '/IM', 'MinecraftLauncher.exe'], capture_output=True)
p.kill()
print('\nall fine')
