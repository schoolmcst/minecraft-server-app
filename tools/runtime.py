"""Tests only. Fetches the Java that the Minecraft Launcher brings along, so that the tests run on what players run on."""
import concurrent.futures, hashlib, json, os, time, urllib.request

ALL = 'https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json'


def get(url, sha1=None):
    for n in range(4):
        try:
            data = urllib.request.urlopen(url, timeout=60).read()
            if sha1 is None or hashlib.sha1(data).hexdigest() == sha1:
                return data
        except OSError:
            if n == 3:
                raise
        time.sleep(2)
    raise OSError('damaged: ' + url)


def fetch(folder, component):
    """Puts it into the folder and returns its version. The component is what a version file calls javaVersion.component."""
    entry = json.loads(get(ALL))['windows-x64' if os.name == 'nt' else 'linux'][component][0]
    files = json.loads(get(entry['manifest']['url'], entry['manifest']['sha1']))['files']
    place = lambda name: os.path.join(folder, *name.split('/'))
    for name, f in files.items():
        if f['type'] == 'directory':
            os.makedirs(place(name), exist_ok=True)

    def one(item):
        name, f = item
        os.makedirs(os.path.dirname(place(name)), exist_ok=True)
        with open(place(name), 'wb') as out:
            out.write(get(f['downloads']['raw']['url'], f['downloads']['raw']['sha1']))
        if f.get('executable') and os.name != 'nt':
            os.chmod(place(name), 0o755)

    with concurrent.futures.ThreadPoolExecutor(16) as pool:
        list(pool.map(one, [x for x in files.items() if x[1]['type'] == 'file']))
    for name, f in files.items():
        if f['type'] == 'link' and not os.path.lexists(place(name)):
            os.symlink(f['target'], place(name))
    return entry['version']['name']
