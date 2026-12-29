#!/usr/bin/env python3
"""Tests only. Stands in for the sign-in servers of Microsoft, Xbox and Minecraft, so that OXYGEN's own sign-in can be tried
without anybody's account. Nothing here talks to the real ones, and the game treats the token it hands out as a wrong one.
   signin.py [port]      GET /be?like=<case> chooses what happens next:
   ok, slow, declined, expired, noxbox, child, country, unlisted, nogame, noname, busy"""
import http.server, json, sys, threading, urllib.parse

APP = '00000000-0000-0000-0000-000000000000'
state = {'like': 'ok', 'asked': 0, 'log': []}


class Stand(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'

    def log_message(self, *a):
        pass

    def answer(self, code, body):
        b = json.dumps(body).encode()
        self.send_response(code)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        like, u = state['like'], urllib.parse.urlparse(self.path)
        if u.path == '/be':
            state.update(like=urllib.parse.parse_qs(u.query)['like'][0], asked=0)
            return self.answer(200, state)
        state['log'].append('GET ' + u.path)
        if self.headers.get('Authorization') != 'Bearer game-token':
            return self.answer(401, {'error': 'UnauthorizedOperationException'})
        if like == 'busy':
            return self.answer(503, {})
        if u.path == '/mc/entitlements/mcstore':
            return self.answer(200, {'items': [] if like == 'nogame' else [{'name': 'product_minecraft'}, {'name': 'game_minecraft'}], 'keyId': '1'})
        if u.path == '/mc/minecraft/profile':
            return self.answer(404, {'path': '/minecraft/profile', 'errorType': 'NOT_FOUND', 'error': 'NOT_FOUND'}) if like in ('nogame', 'noname') \
                else self.answer(200, {'id': '0' * 31 + '1', 'name': 'Player0', 'skins': [], 'capes': []})
        self.answer(404, {})

    def do_POST(self):
        like, raw = state['like'], self.rfile.read(int(self.headers['Content-Length'])).decode()
        state['log'].append('POST ' + self.path)
        if self.path.startswith('/ms/'):
            form = dict(urllib.parse.parse_qsl(raw))
            if form.get('client_id') != APP:
                return self.answer(400, {'error': 'unauthorized_client'})
            if self.path == '/ms/devicecode':
                if form['scope'] != 'XboxLive.signin offline_access':
                    return self.answer(400, {'error': 'invalid_scope'})
                state['asked'] = 0
                return self.answer(200, {'user_code': 'ABCD-EFGH', 'device_code': 'device', 'verification_uri': f'http://localhost:{self.server.server_port}/link', 'expires_in': 900, 'interval': 1, 'message': ''})
            if form['grant_type'] == 'refresh_token':
                return self.answer(200, {'access_token': 'ms-token', 'refresh_token': 'again-2'}) if form['refresh_token'].startswith('again') else self.answer(400, {'error': 'invalid_grant'})
            state['asked'] += 1
            if like == 'declined':
                return self.answer(400, {'error': 'authorization_declined'})
            if like == 'expired':
                return self.answer(400, {'error': 'expired_token'})
            if state['asked'] < (12 if like == 'slow' else 3):
                return self.answer(400, {'error': 'slow_down' if state['asked'] == 1 and like == 'slow' else 'authorization_pending'})
            return self.answer(200, {'access_token': 'ms-token', 'refresh_token': 'again-1', 'expires_in': 3600})
        body = json.loads(raw)
        if self.path == '/xbl':
            return self.answer(200, {'Token': 'xbox', 'DisplayClaims': {'xui': [{'uhs': '42'}]}}) if body['Properties']['RpsTicket'] == 'd=ms-token' else self.answer(401, {})
        if self.path == '/xsts':
            e = {'noxbox': 2148916233, 'child': 2148916238, 'country': 2148916235}.get(like)
            if e:
                return self.answer(401, {'Identity': '0', 'XErr': e, 'Message': '', 'Redirect': ''})
            return self.answer(200, {'Token': 'xsts', 'DisplayClaims': {'xui': [{'uhs': '42'}]}}) if body['RelyingParty'] == 'rp://api.minecraftservices.com/' and body['Properties']['UserTokens'] == ['xbox'] else self.answer(400, {})
        if self.path == '/mc/authentication/login_with_xbox':
            if like == 'unlisted':
                return self.answer(403, {'path': '/authentication/login_with_xbox', 'error': 'FORBIDDEN', 'errorMessage': 'Invalid app registration, see https://aka.ms/AppRegInfo for more information'})
            return self.answer(200, {'username': 'x', 'access_token': 'game-token', 'token_type': 'Bearer', 'expires_in': 86400}) if body['identityToken'] == 'XBL3.0 x=42;xsts' else self.answer(401, {})
        self.answer(404, {})


def settings(port):
    """What the launcher has to be started with to ask this instead of the real servers."""
    at = f'http://localhost:{port}/'
    return [f'-Doxygen.app={APP}', f'-Doxygen.microsoft={at}ms/', f'-Doxygen.xbox={at}xbl', f'-Doxygen.xsts={at}xsts', f'-Doxygen.services={at}mc/']


def start(port):
    s = http.server.ThreadingHTTPServer(('127.0.0.1', port), Stand)
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s


if __name__ == '__main__':
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8097
    print(*settings(port))
    start(port)
    threading.Event().wait()
