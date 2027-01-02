"""Tests only. A real window, real clicks and real keys, on Windows and on Linux."""
import os, re, subprocess, time

WIN = os.name == 'nt'


class Window:
    """A window of one program, or of any if `pid` is None (Windows only). Places are in the program's own units; `grid` is its size in them."""

    def __init__(self, pid, pics, title='Minecraft', grid=(426.7, 240)):
        self.id, self.pid, self.pics, self.title, self.grid = None, pid, pics, title, grid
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
                if self.u.IsWindowVisible(h) and n.value.startswith(self.title) and self.pid in (None, pid.value):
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

    def told(self, file, still=0.8):
        """What can be pressed in OXYGEN's launcher right now, as it says itself (-Doxygen.tell=<file>): names and places. Waits until nothing moves any more."""
        end = time.time() + 30
        while time.time() < end and (not os.path.exists(file) or time.time() - os.path.getmtime(file) < still):
            time.sleep(0.1)
        lines = [l.split('\t') for l in open(file, encoding='utf-8').read().splitlines()]
        self.grid = (int(lines[0][0]), int(lines[0][1]))
        return [(l[0], int(l[1]), int(l[2])) for l in lines[1:]]

    def press(self, file, name, secs=30):
        """Clicks something in OXYGEN's launcher by its name; chosen ones end with " *". Returns what was there."""
        end = time.time() + secs
        while True:
            now = self.told(file)
            for n, x, y in now:
                if n in (name, name + ' *'):
                    self.find()
                    self.click(x, y)
                    time.sleep(0.7)  # until it has written down what is there now
                    return now
            if time.time() > end:
                raise RuntimeError(f'nothing called {name} here: {[n[0] for n in now]}')
            time.sleep(0.5)

    KEYS = {'Escape': (0x1B, 1), 'Shift_R': (0xA1, 0x36), 'x': (0x58, 0x2D), 'y': (0x59, 0x15)}

    def hold(self, name):
        if WIN:
            self.u.keybd_event(*self.KEYS[name], 0, 0)
        else:
            self.sh('xdotool', 'keydown', name)

    def let_go(self, name):
        if WIN:
            self.u.keybd_event(*self.KEYS[name], 2, 0)
        else:
            self.sh('xdotool', 'keyup', name)

    def key(self, name):
        if WIN:
            self.hold(name)
            time.sleep(0.08)
            self.let_go(name)
        else:
            self.sh('xdotool', 'key', name)

    def escape(self):
        self.key('Escape')

    def picture(self, name):
        to = os.path.join(self.pics, f'hand-{name}.png')
        if WIN:
            from PIL import ImageGrab
            ImageGrab.grab((self.x, self.y, self.x + self.w, self.y + self.h), all_screens=True).save(to)
        else:
            self.sh('import', '-window', self.id or 'root', to)
