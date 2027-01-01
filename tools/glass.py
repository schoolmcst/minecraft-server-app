#!/usr/bin/env python3
"""Inventories, advancements, the hotbar and the messages at the corner in dark glass, drawn from the places of their slots, four times as fine as the game's own pictures.
      textures/glass/<name>.png      the back of one kind of inventory, laid out like the game's own picture of it
      textures/glass/parts.png       everything that is drawn on top: buttons, tabs, what shows how far something is
      glass.json                     where each part is on that sheet
The game draws them itself (ui/Glass.java only hands it the other pictures), so everything stays where it is.
      glass.py            writes them all
      glass.py <file>     all of them on one picture, for looking at"""
import json, os, subprocess, sys, tempfile
import numpy as np
from PIL import Image, ImageFilter
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import icons

K = 4  # pixels in one unit of the game's menus
WARM, RED, GREEN, BLUE, SAND = ('#FFC533', '#FF6F5E'), '#FF7D6B', '#6FE3A1', '#8FB4FF', '#EBDCBE'


# ---------------------------------------------------------------- strokes

def pane(x0, y0, x1, y1, r, fill='#fff', a=.08, line=.12, w=.5, ink='#fff'):
    """A piece of glass. Its line runs along the inside of its edge."""
    s = f'<rect x="{x0}" y="{y0}" width="{x1 - x0}" height="{y1 - y0}" rx="{r}" fill="{fill}" fill-opacity="{a}"/>'
    if line:
        s += f'<rect x="{x0 + w / 2}" y="{y0 + w / 2}" width="{x1 - x0 - w}" height="{y1 - y0 - w}" rx="{r - w / 2}" fill="none" stroke="{ink}" stroke-opacity="{line}" stroke-width="{w}"/>'
    return s


def panel(w, h, x=0, y=0): return pane(x, y, x + w, y + h, 7, '#13162A', .925, .18)
def deep(x0, y0, x1, y1, r=4): return pane(x0, y0, x1, y1, r, '#080A16', .59)
def slot(x, y): return pane(x - .5, y - .5, x + 16.5, y + 16.5, 3)
def large(x, y): return pane(x - 4.5, y - 4.5, x + 20.5, y + 20.5, 5)
def rows(x, y, across, down): return ''.join(slot(x + 18 * i, y + 18 * j) for j in range(down) for i in range(across))
def rows20(x, y, n): return ''.join(slot(x + 20 * i, y) for i in range(n))
def yours(y, x=8): return rows(x, y, 9, 3) + rows(x, y + 58, 9, 1)


def stroke(d, w=1.8, ink='#fff', a=.47): return f'<path d="{d}" fill="none" stroke="{ink}" stroke-opacity="{a}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>'


def arrow(x, y, w=22, h=15, thick=1.8, **k):
    m, p = y + h / 2, min(4.5, h / 2 - 1.5)
    return stroke(f'M{x + 2} {m}H{x + w - 2}M{x + w - 2 - p} {m - p}L{x + w - 2} {m}L{x + w - 2 - p} {m + p}', thick, **k)


def plus(x, y, r=4.2, **k): return stroke(f'M{x - r} {y}h{2 * r}M{x} {y - r}v{2 * r}', **k)
def cross(x, y, r=3, **k): return stroke(f'M{x - r} {y - r}l{2 * r} {2 * r}M{x + r} {y - r}l{-2 * r} {2 * r}', **k)


def sign(name, x, y, size, ink='#fff', a=.8, w=2.0):
    """One of the white icons of the menus, {size} high with its middle at {x}, {y}."""
    lines = ''.join(f'<path d="{p.lstrip("*")}"' + (f' fill="{ink}"' if p[0] == '*' else '') + '/>' for p in icons.ICONS[name])
    return f'<g transform="translate({x} {y}) scale({size / 24}) translate(-12 -12)" fill="none" stroke="{ink}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" opacity="{a}">{lines}</g>'


FLAME = 'M12.4 2.9c.4 3.9 5.6 5.7 5.6 11.2a6 6 0 0 1-12 0c0-2.6 1.4-4.2 2.4-6c1.2 1 1.6 2 1.8 3.2c1.8-1.8 2.8-4.8 2.2-8.4z'
def flame(x, y, look): return f'<path transform="translate({x + 7} {y + 7}) scale(.78) translate(-12 -11.5)" d="{FLAME}" {look}/>'


def warm(name, down=True): return f'<linearGradient id="{name}" x1="0" y1="0" x2="{0 if down else 1}" y2="{1 if down else 0}"><stop offset="0" stop-color="{WARM[0]}"/><stop offset="1" stop-color="{WARM[1]}"/></linearGradient>'


RINGS = ((6, 25.2, 2.4), (3.4, 19.4, 1.7), (8.7, 16.4, 1.9), (4.6, 11.4, 1.5), (8.8, 7.6, 1.3), (5.4, 3, 1.1))
def rings(x, y, a): return ''.join(f'<circle cx="{x + cx}" cy="{y + cy}" r="{r}" fill="#fff" fill-opacity="{a * .25}" stroke="#fff" stroke-opacity="{a}" stroke-width=".9"/>' for cx, cy, r in RINGS)
def drop(x, y, **k): return stroke(f'M{x + 4.5} {y + 2}V{y + 25.6}M{x + 1.4} {y + 22.4}L{x + 4.5} {y + 25.6}L{x + 7.6} {y + 22.4}', **k)


def steps(x, y, n):
    """A small pyramid of so many layers, for the beacon; {x} is its middle and {y} where it stands."""
    s = ''
    for i in range(n):
        half = 4.5 + 3 * (n - 1 - i)
        s += pane(x - half, y - 4.4 * (i + 1) + .5, x + half, y - 4.4 * i, 1.1, GREEN, .5, .4, .4)
    return s + pane(x - 1.9, y - 4.4 * n - 3.8, x + 1.9, y - 4.4 * n - .1, .9, '#9FEAFF', .9, .9, .4)


# ---------------------------------------------------------------- the backs

def furnace(): return panel(176, 166) + slot(56, 17) + slot(56, 53) + large(116, 35) + flame(56, 36, 'fill="#fff" fill-opacity=".10" stroke="#fff" stroke-opacity=".22" stroke-width=".9"') + arrow(79, 34, 24, 16, a=.2) + yours(84)
def horse(): return panel(176, 166) + deep(25, 17, 79, 71) + yours(84)
def book(): return panel(147, 166, 1, 1) + sign('search', 18, 20, 11, a=.6)


def window():
    """The page of the advancements has a hole in the middle, the game draws the tree behind it."""
    def around(x0, y0, x1, y1, r): return f'M{x0 + r} {y0}H{x1 - r}a{r} {r} 0 0 1 {r} {r}V{y1 - r}a{r} {r} 0 0 1 {-r} {r}H{x0 + r}a{r} {r} 0 0 1 {-r} {-r}V{y0 + r}a{r} {r} 0 0 1 {r} {-r}z'
    return f'<path fill-rule="evenodd" d="{around(0, 0, 252, 140, 7)}{around(9, 18, 243, 131, 4)}" fill="#13162A" fill-opacity=".96"/>' + pane(0, 0, 252, 140, 7, '#fff', 0, .18) + pane(8.5, 17.5, 243.5, 131.5, 4.5, '#fff', 0, .2)


BACKS = {
    'inventory': lambda: panel(176, 166) + rows(8, 8, 1, 4) + slot(77, 62) + deep(25, 7, 76, 79) + rows(98, 18, 2, 2) + arrow(135, 29, 16, 13) + slot(154, 28) + yours(84),
    'crafting_table': lambda: panel(176, 166) + rows(30, 17, 3, 3) + arrow(90, 35) + large(124, 35) + yours(84),
    'generic_54': lambda: panel(176, 222) + rows(8, 18, 9, 6) + yours(140),
    'shulker_box': lambda: panel(176, 167) + rows(8, 18, 9, 3) + yours(84),
    'dispenser': lambda: panel(176, 166) + rows(62, 17, 3, 3) + yours(84),
    'hopper': lambda: panel(176, 133) + rows(44, 20, 5, 1) + yours(51),
    'furnace': furnace, 'blast_furnace': furnace, 'smoker': furnace,
    'anvil': lambda: panel(176, 166) + sign('hammer', 31, 22, 26, a=.4, w=1.5) + slot(27, 47) + plus(59.5, 55) + slot(76, 47) + arrow(102, 48) + slot(134, 47) + yours(84),
    'smithing': lambda: panel(176, 166) + sign('hammer', 23, 23, 26, a=.4, w=1.5) + rows(8, 48, 3, 1) + arrow(68, 49) + slot(98, 48) + deep(121, 10, 168, 78) + yours(84),
    'grindstone': lambda: panel(176, 166) + deep(43, 13, 71, 62) + slot(49, 19) + slot(49, 40) + arrow(95, 34) + slot(129, 34) + yours(84),
    'cartography_table': lambda: panel(176, 166) + slot(15, 15) + plus(23, 42) + slot(15, 52) + arrow(38, 34) + deep(64, 10, 136, 82) + large(145, 39) + yours(84),
    'loom': lambda: panel(176, 166) + slot(13, 26) + slot(33, 26) + slot(23, 45) + deep(58.5, 11.5, 117.5, 70.5, 3.5) + deep(118.5, 11.5, 132.5, 70.5, 3.5) + deep(139, 6, 163, 50, 3.5) + large(143, 57) + yours(84),
    'stonecutter': lambda: panel(176, 166) + slot(20, 33) + deep(50.5, 12.5, 117.5, 69.5, 3.5) + deep(118.5, 12.5, 132.5, 69.5, 3.5) + large(143, 33) + yours(84),
    'enchanting_table': lambda: panel(176, 166) + slot(15, 47) + slot(35, 47) + deep(58.5, 12.5, 169.5, 72.5, 5) + yours(84),
    'brewing_stand': lambda: panel(176, 166) + slot(17, 17) + slot(79, 17) + stroke('M87 35V56M64 50q0-4 4-4H106q4 0 4 4', 1.2, a=.25) + deep(59, 43, 79, 49, 2) + slot(56, 51) + slot(79, 58) + slot(102, 51)
                     + rings(63, 14, .16) + drop(97, 16, a=.2) + yours(84),
    'beacon': lambda: panel(230, 219) + deep(8, 19, 116, 97, 5) + deep(120, 19, 222, 97, 5) + steps(24, 42, 1) + steps(24, 67, 2) + steps(24, 92, 3) + steps(167, 43, 4) + slot(136, 110) + yours(137, 36),
    'villager': lambda: panel(276, 166) + deep(4, 17, 93.5, 159, 3.5) + deep(93.5, 17, 100.5, 159, 2.5) + slot(136, 37) + slot(162, 37) + arrow(186, 38) + large(220, 37) + yours(84, 108),
    'horse': horse, 'nautilus': horse,
    'crafter': lambda: panel(176, 166) + rows(26, 17, 3, 3) + arrow(112, 36, 17, 14) + large(134, 35) + yours(84),
    'creative_inventory/tab_items': lambda: panel(195, 136) + rows(9, 18, 9, 5) + rows(9, 112, 9, 1) + deep(174, 17, 188, 129, 3.5),
    'creative_inventory/tab_item_search': lambda: panel(195, 136) + deep(80, 4, 170, 16, 3) + rows(9, 18, 9, 5) + rows(9, 112, 9, 1) + deep(174, 17, 188, 129, 3.5),
    'creative_inventory/tab_inventory': lambda: panel(195, 136) + slot(54, 6) + slot(54, 33) + slot(108, 6) + slot(108, 33) + slot(35, 20) + deep(73, 6, 105, 49) + rows(9, 54, 9, 3) + rows(9, 112, 9, 1) + slot(173, 112) + sign('cross', 181, 120, 12, RED, .8),
    'recipe_book': book,
    'advancements/window': window,
}
WIDE = {'villager': 512}  # all others are 256 by 256, like the game's


# ---------------------------------------------------------------- the parts

def tile(w, h, r=4, a=.08, line=.14, ink='#fff', fill='#fff', inset=.5): return pane(inset, inset, w - inset, h - inset, r, fill, a, line, .5, ink)
def ring(w, h, r=4, a=1, inset=.5): return pane(inset, inset, w - inset, h - inset, r, '#fff', .0, a, .9)
def full(w, h, r=4, a=.42, inset=.5): return pane(inset, inset, w - inset, h - inset, r, '#fff', a, 0)
def bar(w, h, look): return f'<rect x=".5" y=".5" width="{w - 1}" height="{h - 1}" rx="{(h - 1) / 2}" {look}/>'


def tab(w, h, side, a, line):
    """Rounded on the side that points away from the inventory, open on the other one."""
    r = 6
    d = {'top': f'M1 {h}V{4 + r}a{r} {r} 0 0 1 {r} {-r}H{w - 1 - r}a{r} {r} 0 0 1 {r} {r}V{h}', 'bottom': f'M1 0V{h - 4 - r}a{r} {r} 0 0 0 {r} {r}H{w - 1 - r}a{r} {r} 0 0 0 {r} {-r}V0',
         'left': f'M{w} 1H{3 + r}a{r} {r} 0 0 0 {-r} {r}V{h - 1 - r}a{r} {r} 0 0 0 {r} {r}H{w}', 'right': f'M0 1H{w - 3 - r}a{r} {r} 0 0 1 {r} {r}V{h - 1 - r}a{r} {r} 0 0 1 {-r} {r}H0'}[side]
    return f'<path d="{d}" fill="#13162A" fill-opacity="{a}"/>', f'<path d="{d}" fill="none" stroke="#fff" stroke-opacity="{line}" stroke-width="{.5 if line < 1 else 1}"/>'


PARTS = {}  # name: (width, height, border, drawings from the back to the front, each with 1 if it is in the accent color)


def part(names, w, h, plain='', accent='', over='', border=0):
    for n in names.split():
        PARTS[n] = (w, h, border, [(d, tinted) for d, tinted in ((plain, 0), (accent, 1), (over, 0)) if d])


def parts():
    box = 'container/'
    part(box + 'slot', 18, 18, slot(1, 1))
    part(box + 'slot_highlight_back', 24, 24, pane(3.5, 3.5, 20.5, 20.5, 3, '#fff', .16, 0))
    part(box + 'slot_highlight_front', 24, 24, '', pane(3.3, 3.3, 20.7, 20.7, 3.2, '#fff', 0, 1, .8))
    wrong = arrow(3, 3, 22, 15, ink='#C5503F', a=1) + cross(12.5, 10.5, 4.4, w=2.6, ink='#13162A', a=1) + cross(12.5, 10.5, 4.4, w=1.8, ink=RED, a=1)
    part(' '.join(box + n + '/error' for n in ('anvil', 'cartography_table', 'grindstone', 'smithing')) + ' ' + box + 'villager/out_of_stock', 28, 21, wrong)
    part(box + 'loom/error', 26, 26, pane(.5, .5, 25.5, 25.5, 5, RED, .16, .9, .8, RED))
    part(box + 'anvil/text_field', 110, 16, deep(0, 0, 110, 16, 4))
    part(box + 'anvil/text_field_disabled', 110, 16, pane(0, 0, 110, 16, 4, '#080A16', .3, .07))

    b = box + 'beacon/'
    part(b + 'button', 22, 22, tile(22, 22))
    part(b + 'button_disabled', 22, 22, tile(22, 22, a=.025, line=.07))
    part(b + 'button_highlighted', 22, 22, tile(22, 22, a=.16), ring(22, 22))
    part(b + 'button_selected', 22, 22, tile(22, 22), full(22, 22) + ring(22, 22))
    part(b + 'confirm', 18, 18, sign('check', 9, 9, 15, GREEN, 1, 2.6))
    part(b + 'cancel', 18, 18, sign('cross', 9, 9, 14, RED, 1, 2.6))

    for kind in ('furnace', 'blast_furnace', 'smoker'):
        part(box + kind + '/burn_progress', 24, 16, '', arrow(0, 0, 24, 16, a=1))
        part(box + kind + '/lit_progress', 14, 14, '<defs>' + warm('f') + '</defs>' + flame(0, 0, 'fill="url(#f)" stroke="#FFE9B0" stroke-opacity=".8" stroke-width=".7"'))
    b = box + 'brewing_stand/'
    part(b + 'brew_progress', 9, 28, '', drop(0, 0, a=1))
    part(b + 'bubbles', 12, 29, rings(0, 0, .95))
    part(b + 'fuel_length', 18, 4, '<defs>' + warm('g', False) + '</defs>' + bar(18, 4, 'fill="url(#g)"'))

    b = box + 'bundle/'  # what is in a bundle, in the hint for it
    part(b + 'slot_background', 24, 24, pane(1, 1, 23, 23, 4, '#fff', .08, .14))
    part(b + 'slot_highlight_back', 24, 24, pane(1, 1, 23, 23, 4, '#fff', .16, 0))
    part(b + 'slot_highlight_front', 24, 24, '', pane(1, 1, 23, 23, 4, '#fff', 0, 1, .9))
    part(b + 'bundle_progressbar_border', 24, 13, pane(0, 0, 24, 13, 5, '#fff', .05, .4), border=6)  # this one is drawn over the other two
    part(b + 'bundle_progressbar_fill', 24, 13, '', pane(0, 1, 24, 12, 4, '#fff', .75, 0), border=5)
    part(b + 'bundle_progressbar_full', 24, 13, pane(0, 1, 24, 12, 4, RED, .85, 0), border=5)

    b = box + 'cartography_table/'
    paper = lambda x0, y0, x1, y1: pane(x0, y0, x1, y1, 2, SAND, 1, .35, .8, '#8A6F45')
    part(b + 'map', 66, 66, paper(0, 0, 66, 66))
    part(b + 'scaled_map', 66, 66, paper(0, 0, 66, 66) + '<g fill="none" stroke="#8A6F45" stroke-opacity=".6"><rect x="5" y="5" width="56" height="56" rx="1.5" stroke-width=".8" stroke-dasharray="2.4 1.8"/><rect x="19" y="19" width="28" height="28" rx="1.5" stroke-width="1"/></g>')
    part(b + 'duplicated_map', 50, 66, paper(0, 0, 50, 66))
    part(b + 'locked', 10, 14, pane(1, 6, 9, 13, 1.6, '#FFC533', 1, .5, .5, '#7A4A00') + stroke('M2.9 6V4.2a2.1 2.1 0 0 1 4.2 0V6', 1.4, '#FFC533', 1))
    b = box + 'crafter/'
    part(b + 'disabled_slot', 18, 18, pane(.5, .5, 17.5, 17.5, 3, '#080A16', .7, .06) + cross(9, 9, 2.6, w=1.3, a=.3))
    part(b + 'powered_redstone', 16, 16, sign('bolt', 8, 8, 15, RED, 1, 2))
    part(b + 'unpowered_redstone', 16, 16, sign('bolt', 8, 8, 15, '#fff', .28, 1.7))

    b = box + 'creative_inventory/'
    for side in ('top', 'bottom'):
        fill, line = tab(26, 28, side, .72, .14)
        lit, edge = tab(26, 28, side, .925, 1)
        off = '' if side == 'top' else ' transform="translate(0 4)"'
        part(b + f'tab_{side}_unselected', 26, 32, f'<g{off}>{fill}{line}</g>')
        part(b + f'tab_{side}_selected', 26, 32, f'<g{off}>{lit}</g>', f'<g{off}>{edge}</g>')
    for n, w, h in (('creative_inventory', 12, 15), ('loom', 12, 15), ('stonecutter', 12, 15), ('villager', 6, 27)):
        r = 1.8 if w == 6 else 3
        part(box + n + '/scroller', w, h, pane(.5, .5, w - .5, h - .5, r, '#fff', .55, .3))
        part(box + n + '/scroller_disabled', w, h, pane(.5, .5, w - .5, h - .5, r, '#fff', .12, .08))

    b = box + 'enchanting_table/'
    part(b + 'enchantment_slot', 108, 19, tile(108, 19))
    part(b + 'enchantment_slot_disabled', 108, 19, tile(108, 19, a=.02, line=.07))
    part(b + 'enchantment_slot_highlighted', 108, 19, tile(108, 19, a=.14), ring(108, 19))
    gem = lambda x, y, ink, a: f'<path d="M{x} {y - 3.1}L{x + 2.5} {y}L{x} {y + 3.1}L{x - 2.5} {y}z" fill="{ink}" fill-opacity="{a}" stroke="{ink}" stroke-opacity="{min(1, a * 1.4)}" stroke-width=".7" stroke-linejoin="round"/>'
    for n, at in ((1, ((8, 8),)), (2, ((4.9, 8), (11.1, 8))), (3, ((8, 4.4), (4.4, 10.8), (11.6, 10.8)))):
        part(b + f'level_{n}', 16, 16, ''.join(gem(x, y, BLUE, .9) for x, y in at))
        part(b + f'level_{n}_disabled', 16, 16, ''.join(gem(x, y, '#fff', .16) for x, y in at))

    b = 'hud/'  # what is at the bottom of the screen while you play
    part(b + 'hotbar', 182, 22, pane(0, 0, 182, 22, 5, '#0A0D1C', .68, .16) + rows20(3, 3, 9))
    part(b + 'hotbar_selection', 24, 23, pane(3.5, 3.5, 20.5, 20.5, 3, '#fff', .14, 0), pane(2.6, 2.6, 21.4, 21.4, 4, '#fff', 0, 1, 1))
    part(b + 'hotbar_offhand_left', 29, 24, pane(0, 1, 22, 23, 5, '#0A0D1C', .68, .16) + slot(3, 4))
    part(b + 'hotbar_offhand_right', 29, 24, pane(7, 1, 29, 23, 5, '#0A0D1C', .68, .16) + slot(10, 4))
    for kind, light, full_ in (('experience_bar', '#C2F575', '#7BE05A'), ('jump_bar', '#A8DBFF', '#5AA8FF')):
        part(b + kind + '_background', 182, 5, bar(182, 5, 'fill="#0A0D1C" fill-opacity=".72" stroke="#fff" stroke-opacity=".16" stroke-width=".5"'))
        part(b + kind + '_progress', 182, 5, f'<defs><linearGradient id="{kind}" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="{full_}"/><stop offset="1" stop-color="{light}"/></linearGradient></defs>' + bar(182, 5, f'fill="url(#{kind})"'))
    part(b + 'jump_bar_cooldown', 182, 5, bar(182, 5, f'fill="{RED}" fill-opacity=".8"'))
    part(b + 'locator_bar_background', 182, 5, bar(182, 5, 'fill="#0A0D1C" fill-opacity=".72" stroke="#fff" stroke-opacity=".16" stroke-width=".5"'))
    part(' '.join('toast/' + n for n in ('advancement', 'recipe', 'system', 'tutorial', 'now_playing')), 32, 32, pane(0, 0, 32, 32, 7, '#13162A', .94, .22), border=8)  # messages at the corner
    part(b + 'effect_background', 24, 24, pane(0, 0, 24, 24, 5, '#0A0D1C', .68, .16))
    part(b + 'effect_background_ambient', 24, 24, pane(0, 0, 24, 24, 5, '#0A0D1C', .68, .8, .7, '#9FEAFF'))

    part(box + 'horse/chest_slots', 90, 54, rows(1, 1, 5, 3))
    part(box + 'inventory/effect_background', 32, 32, pane(0, 0, 32, 32, 6, '#13162A', .925, .18), border=8)
    part(box + 'inventory/effect_background_ambient', 32, 32, pane(0, 0, 32, 32, 6, '#13162A', .925, .8, .7, '#9FEAFF'), border=8)
    for kind, w, h in (('loom/pattern', 14, 14), ('stonecutter/recipe', 16, 18)):
        part(box + kind, w, h, tile(w, h, 2.6))
        part(box + kind + '_highlighted', w, h, tile(w, h, 2.6, .16), ring(w, h, 2.6))
        part(box + kind + '_selected', w, h, tile(w, h, 2.6), full(w, h, 2.6) + ring(w, h, 2.6))
    b = box + 'villager/'
    part(b + 'experience_bar_background', 102, 5, bar(102, 5, 'fill="#080A16" fill-opacity=".7" stroke="#fff" stroke-opacity=".14" stroke-width=".5"'))
    part(b + 'experience_bar_current', 102, 5, '', bar(102, 5, 'fill="#fff"'))
    part(b + 'experience_bar_result', 102, 5, bar(102, 5, 'fill="#fff" fill-opacity=".55"'))
    part(b + 'trade_arrow', 10, 9, arrow(-1, 0, 12, 9, 1.4, a=.6))
    part(b + 'trade_arrow_out_of_stock', 10, 9, arrow(-1, 0, 12, 9, 1.4, a=.25) + cross(5, 4.5, 2.6, w=1.3, ink=RED, a=1))
    part(b + 'discount_strikethrough', 9, 2, f'<rect y=".5" width="9" height="1" rx=".5" fill="{RED}"/>')

    b = 'recipe_book/'
    part(b + 'button', 20, 18, tile(20, 18, 4.5, .1, .18) + sign('book', 10, 9, 13, a=.9))
    part(b + 'button_highlighted', 20, 18, tile(20, 18, 4.5, .18) + sign('book', 10, 9, 13, a=1), ring(20, 18, 4.5))
    for kind, icon in (('filter', 'hammer'), ('furnace_filter', 'flame')):
        part(b + kind + '_disabled', 26, 16, tile(26, 16, 4.5, .1, .18) + sign(icon, 13, 8, 12, a=.75))
        part(b + kind + '_disabled_highlighted', 26, 16, tile(26, 16, 4.5, .18) + sign(icon, 13, 8, 12, a=1), ring(26, 16, 4.5))
        part(b + kind + '_enabled', 26, 16, tile(26, 16, 4.5, .1), full(26, 16, 4.5) + ring(26, 16, 4.5), sign(icon, 13, 8, 12, a=1))
        part(b + kind + '_enabled_highlighted', 26, 16, tile(26, 16, 4.5, .24), full(26, 16, 4.5) + ring(26, 16, 4.5), sign(icon, 13, 8, 12, a=1))
    for n, d in (('forward', 'M4 4l4.5 4.5L4 13'), ('backward', 'M8 4L3.5 8.5L8 13')):
        part(b + f'page_{n}', 12, 17, stroke(d, a=.75))
        part(b + f'page_{n}_highlighted', 12, 17, '', stroke(d, 2.2, a=1))
    behind = stroke('M4.5 24.2H21a3.2 3.2 0 0 0 3.2-3.2V4.5', .8, a=.35)
    for n, ink, a, line in (('craftable', '#fff', .09, .16), ('uncraftable', RED, .13, .4)):
        part(b + f'slot_{n}', 25, 25, pane(.5, .5, 24.5, 24.5, 4, ink, a, line, .5, ink))
        part(b + f'slot_many_{n}', 25, 25, pane(.5, .5, 22.8, 22.8, 4, ink, a, line, .5, ink) + behind)
    part(b + 'slot_highlight_back', 25, 25, pane(.5, .5, 24.5, 24.5, 4, '#fff', .12, 0))
    part(b + 'slot_highlight_front', 25, 25, '', ring(25, 25))
    fill, line = tab(30, 27, 'left', .72, .14)
    lit, edge = tab(32, 27, 'left', .925, 1)
    part(b + 'tab', 35, 27, fill + line)
    part(b + 'tab_selected', 35, 27, lit, edge)
    part(b + 'overlay_recipe', 32, 32, pane(0, 0, 32, 32, 6, '#13162A', .97, .3), border=8)
    for kind in ('crafting_overlay', 'furnace_overlay'):
        part(b + kind, 24, 24, tile(24, 24))
        part(b + kind + '_highlighted', 24, 24, tile(24, 24, a=.16), ring(24, 24))
        part(b + kind + '_disabled', 24, 24, tile(24, 24, a=.13, line=.4, ink=RED, fill=RED))
        part(b + kind + '_disabled_highlighted', 24, 24, tile(24, 24, a=.22, line=.4, ink=RED, fill=RED), ring(24, 24))


    b = 'advancements/'
    for side, like, ends, w, h, move in (('above', 'top', ('left', 'middle', 'right'), 28, 32, ''), ('below', 'bottom', ('left', 'middle', 'right'), 28, 32, 'translate(0 4)'),
                                         ('left', 'left', ('top', 'middle', 'bottom'), 32, 28, ''), ('right', 'right', ('top', 'middle', 'bottom'), 32, 28, 'translate(4 0)')):
        flat = side in ('above', 'below')
        fill, line = tab(28, 28, like, .72, .14)
        lit, edge = tab(28, 28, like, .925, 1)
        names = [b + f'tab_{side}_{e}' for e in ends]
        part(' '.join(names), w, h, f'<g transform="{move}">{fill}{line}</g>')
        part(' '.join(n + '_selected' for n in names), w, h, f'<g transform="{move}">{lit}</g>', f'<g transform="{move}">{edge}</g>')
    star = 'M13 1L16.6 4.4L21.5 4.5L21.6 9.4L25 13L21.6 16.6L21.5 21.5L16.6 21.6L13 25L9.4 21.6L4.5 21.5L4.4 16.6L1 13L4.4 9.4L4.5 4.5L9.4 4.4z'
    shapes = {'task': '<rect x="2" y="2" width="22" height="22" rx="5" {}/>', 'goal': '<circle cx="13" cy="13" r="11.5" {}/>', 'challenge': f'<path d="{star}" stroke-linejoin="round" {{}}/>'}
    for n, shape in shapes.items():
        dark = shape.format('fill="#13162A" fill-opacity=".94" stroke="#fff" stroke-opacity=".34" stroke-width=".8"')
        part(b + n + '_frame_unobtained', 26, 26, dark)
        part(b + n + '_frame_obtained', 26, 26, shape.format('fill="#13162A"'), shape.format('fill="#fff" fill-opacity=".62" stroke="#fff" stroke-width="1"'))
    part(b + 'box_unobtained', 32, 26, pane(0, 0, 32, 26, 5, '#2B3658', 1, .3), border=8)
    part(b + 'box_obtained', 32, 26, pane(0, 0, 32, 26, 5, '#13162A', 1, 0), pane(0, 0, 32, 26, 5, '#fff', .55, .9), border=8)
    part(b + 'title_box', 32, 20, pane(0, 0, 32, 20, 5, '#13162A', .98, .26), border=8)


# ---------------------------------------------------------------- making pictures of it

def picture(w, h, inside):
    with tempfile.TemporaryDirectory() as t:
        src, out = os.path.join(t, 'a.svg'), os.path.join(t, 'a.png')
        with open(src, 'w') as f:
            f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w * K}" height="{h * K}" viewBox="0 0 {w} {h}">{inside}</svg>')
        subprocess.run(['rsvg-convert', src, '-o', out], check=True)
        return bleed(Image.open(out).convert('RGBA'))


def bleed(im, far=6):
    """Gives what can't be seen the color of what is next to it. The game mixes neighbors, and black ones would leave dark edges."""
    a = np.asarray(im).astype(np.float32)
    c, solid = a[..., :3] * (a[..., 3:] > 0), (a[..., 3] > 0).astype(np.float32)
    for _ in range(far):
        near = sum(np.roll(solid, s, (0, 1)) for s in ((0, 1), (0, -1), (1, 0), (-1, 0)))
        mixed = sum(np.roll(c, s, (0, 1)) for s in ((0, 1), (0, -1), (1, 0), (-1, 0))) / np.maximum(near, 1)[..., None]
        new = (solid == 0) & (near > 0)
        c[new], solid[new] = mixed[new], 1
    a[..., :3] = c
    return Image.fromarray(a.round().astype(np.uint8), 'RGBA')


def sheet():
    """Every different drawing once, side by side, and where it is."""
    parts()
    small, places = {}, {}
    for w, h, border, drawings in PARTS.values():
        for look, tinted in drawings:
            small.setdefault((w, h, look), None)
    x = y = high = 0
    wide = 256
    for key in sorted(small, key=lambda k: (-k[1], -k[0])):
        w, h = key[0], key[1]
        if x + w + 1 > wide:
            x, y, high = 0, y + high + 1, 0
        small[key] = (x, y)
        x, high = x + w + 1, max(high, h)
    tall = y + high
    im = Image.new('RGBA', (wide * K, tall * K), (255, 255, 255, 0))
    for (w, h, look), (x, y) in small.items():
        im.paste(picture(w, h, look), (x * K, y * K))
    for n, (w, h, border, drawings) in PARTS.items():
        places[n] = [[*small[(w, h, look)], w, h, border, tinted] for look, tinted in drawings]
    return im, {'width': wide, 'height': tall, 'parts': places}


def write(assets):
    to = os.path.join(assets, 'textures', 'glass')
    for n, draw in BACKS.items():
        p = os.path.join(to, n + '.png')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        picture(WIDE.get(n, 256), 256, draw()).save(p, optimize=True)
        smooth(p)
    im, places = sheet()
    im.save(os.path.join(to, 'parts.png'), optimize=True)
    smooth(os.path.join(to, 'parts.png'))
    with open(os.path.join(assets, 'glass.json'), 'w') as f:
        f.write('{"width": %d, "height": %d, "parts": {\n' % (places['width'], places['height']) + ',\n'.join(f'"{n}": {json.dumps(p)}' for n, p in places['parts'].items()) + '\n}}\n')


def smooth(p):
    with open(p + '.mcmeta', 'w') as f:
        json.dump({'texture': {'blur': True, 'clamp': True}}, f)


def show(out):
    """All of them on something like grass, with the accent color of a sunrise."""
    ims = [picture(WIDE.get(n, 256), 256, d()).crop((0, 0, (276 if n == 'villager' else 232) * K, 224 * K)) for n, d in BACKS.items()]
    im, _ = sheet()
    across, w, h = 5, 280 * K, 226 * K
    big = Image.new('RGBA', (across * w, (len(ims) + across - 1) // across * h + im.height), '#5E7F4A')
    for i, p in enumerate(ims):
        big.alpha_composite(p, (i % across * w, i // across * h))
    big.alpha_composite(im, (0, big.height - im.height))
    big.resize((big.width // 3, big.height // 3), Image.LANCZOS).convert('RGB').save(out)


if __name__ == '__main__':
    if len(sys.argv) > 1:
        show(sys.argv[1])
    else:
        write(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'client', 'src', 'main', 'resources', 'assets', 'oxygen'))
