"""The small sign next to the names of those who play with OXYGEN: a bubble with a ring, as in the icon. tools/art.py writes it."""
import json, os
from PIL import Image
from cloth import svg


def write(assets):
    n = 32
    im = svg(n, n, '<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFC94A"/><stop offset=".55" stop-color="#FF6F5E"/><stop offset="1" stop-color="#F0529C"/></linearGradient></defs>'
                   '<circle cx="13.5" cy="17.5" r="10" fill="none" stroke="url(#g)" stroke-width="6"/><circle cx="26.5" cy="6.5" r="4.5" fill="#FF8A7A"/>')
    os.makedirs(os.path.join(assets, 'textures', 'font'), exist_ok=True)
    im.save(os.path.join(assets, 'textures', 'font', 'badge.png'))
    with open(os.path.join(assets, 'font', 'badge.json'), 'w') as f:
        json.dump({'providers': [{'type': 'bitmap', 'file': 'oxygen:font/badge.png', 'ascent': 8, 'height': 9, 'chars': ['\ue000']}]}, f)
        f.write('\n')
