"""Draws the 3D letters of the biome list: one grey atlas (tinted in game) and BiomeFont.java with the widths.
Run: py -3 tools/font.py   (from the project root; optional argument: path of a preview PNG)"""
import zlib, struct, sys, hashlib
G = {
'A':"01110/10001/10001/11111/10001/10001/10001",'B':"11110/10001/10001/11110/10001/10001/11110",
'C':"01111/10000/10000/10000/10000/10000/01111",'D':"11110/10001/10001/10001/10001/10001/11110",
'E':"11111/10000/10000/11110/10000/10000/11111",'F':"11111/10000/10000/11110/10000/10000/10000",
'G':"01111/10000/10000/10011/10001/10001/01110",'H':"10001/10001/10001/11111/10001/10001/10001",
'I':"111/010/010/010/010/010/111",'J':"00111/00001/00001/00001/00001/10001/01110",
'K':"10001/10010/10100/11000/10100/10010/10001",'L':"10000/10000/10000/10000/10000/10000/11111",
'M':"1000001/1100011/1010101/1001001/1000001/1000001/1000001",'N':"100001/110001/101001/100101/100011/100001/100001",
'O':"01110/10001/10001/10001/10001/10001/01110",'P':"11110/10001/10001/11110/10000/10000/10000",
'Q':"01110/10001/10001/10001/10101/10010/01101",'R':"11110/10001/10001/11110/10100/10010/10001",
'S':"01111/10000/10000/01110/00001/00001/11110",'T':"11111/00100/00100/00100/00100/00100/00100",
'U':"10001/10001/10001/10001/10001/10001/01110",'V':"10001/10001/10001/10001/10001/01010/00100",
'W':"1000001/1000001/1000001/1001001/1010101/1100011/1000001",'X':"10001/10001/01010/00100/01010/10001/10001",
'Y':"10001/10001/01010/00100/00100/00100/00100",'Z':"11111/00001/00010/00100/01000/10000/11111",
'0':"01110/10001/10011/10101/11001/10001/01110",'1':"010/110/010/010/010/010/111",
'2':"01110/10001/00001/00110/01000/10000/11111",'3':"11110/00001/00001/01110/00001/00001/11110",
'4':"10001/10001/10001/11111/00001/00001/00001",'5':"11111/10000/11110/00001/00001/10001/01110",
'6':"01110/10000/10000/11110/10001/10001/01110",'7':"11111/00001/00010/00100/00100/00100/00100",
'8':"01110/10001/10001/01110/10001/10001/01110",'9':"01110/10001/10001/01111/00001/00001/01110",
'-':"000/000/000/111/000/000/000",'.':"0/0/0/0/0/0/1",':':"0/0/1/0/1/0/0","'":"1/1/0/0/0/0/0",'’':"1/1/0/0/0/0/0",
'♂':"00111/00011/00101/01100/10010/10010/01100",'♀':"01110/10001/10001/01110/00100/01110/00100",
'•':"00/00/00/11/11/00/00",
'Б':"11111/10000/10000/11110/10001/10001/11110",'Г':"11111/10000/10000/10000/10000/10000/10000",
'Д':"001110/010010/010010/010010/010010/111111/100001",'Ж':"1001001/1001001/0101010/0011100/0101010/1001001/1001001",
'З':"11110/00001/00001/01110/00001/00001/11110",'И':"100001/100001/100011/100101/101001/110001/100001",
'Л':"00111/01001/01001/01001/01001/01001/10001",'П':"11111/10001/10001/10001/10001/10001/10001",
'У':"10001/10001/10001/01111/00001/00001/11110",'Ф':"0011100/0101010/1001001/1001001/0101010/0011100/0001000",
'Ц':"100010/100010/100010/100010/100010/111111/000001",'Ч':"10001/10001/10001/01111/00001/00001/00001",
'Ш':"1001001/1001001/1001001/1001001/1001001/1001001/1111111",
'Щ':"10010010/10010010/10010010/10010010/10010010/11111111/00000001",
'Ъ':"110000/010000/010000/011110/010001/010001/011110",'Ы':"1000001/1000001/1000001/1111001/1000101/1000101/1111001",
'Ь':"10000/10000/10000/11110/10001/10001/11110",'Э':"11110/00001/00001/01111/00001/00001/11110",
'Ю':"1001110/1010001/1010001/1110001/1010001/1010001/1001110",'Я':"01111/10001/10001/01111/00101/01001/10001",
}
for c, l in zip('АВЕКМНОРСТХ', 'ABEKMHOPCTX'): G[c] = G[l]
ACC = {'Ё': ('Е', "01010/00000"), 'Й': ('И', "001100/000000"), 'É': ('E', "00110/00000")}
K, OUT, EXT, BOLD = 4, 3, 6, 2
CH = 9 * K + 2 * OUT + EXT          # 48
def h(*a): return hashlib.md5(repr(a).encode()).digest()[0]
def glyph(c):
    acc = ACC.get(c)
    rows = (acc[1] if acc else None, G[acc[0]] if acc else G[c])
    body = rows[1].split('/'); w = len(body[0])
    top = rows[0].split('/') if acc else ['0' * w] * 2
    bits = top + body
    W = w * K + BOLD + 2 * OUT
    face = [[0] * W for _ in range(CH)]
    for y, r in enumerate(bits):
        for x, b in enumerate(r):
            if b == '1':
                for dy in range(K):
                    for dx in range(K + BOLD): face[OUT + y * K + dy][OUT + x * K + dx] = 1
    side = [[0] * W for _ in range(CH)]
    for y in range(CH):
        for x in range(W):
            if not face[y][x] and any(y - e >= 0 and face[y - e][x] for e in range(1, EXT + 1)): side[y][x] = 1
    img = [[(0, 0)] * W for _ in range(CH)]
    for y in range(CH):
        for x in range(W):
            if face[y][x]:
                t = (y - OUT) / (9 * K)
                v = 255 - 70 * max(0, t - .22)
                n = h(c, x // 4, y // 4)
                v += (n % 5 - 2) * 9
                if not face[y - 1][x]: v = 255
                img[y][x] = (max(150, min(255, int(v))), 255)
            elif side[y][x]:
                img[y][x] = (62 + (h(c, x // 4, y // 3) % 3) * 8, 255)
            elif any(0 <= y + a < CH and 0 <= x + b < W and (face[y + a][x + b] or side[y + a][x + b])
                     for a in range(-OUT, OUT + 1) for b in range(-OUT, OUT + 1)):
                img[y][x] = (18, 255)
    return W, img
def png(path, rows):
    h_, w_ = len(rows), len(rows[0])
    raw = b''.join(b'\0' + bytes(v for p in r for v in p) for r in rows)
    ch = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', w_, h_, 8, 6, 0, 0, 0)) + ch(b'IDAT', zlib.compress(raw, 9)) + ch(b'IEND', b''))
def main():
    chars = list(G) + list(ACC); gs = {c: glyph(c) for c in chars}
    CW = 40; COLS = 12; R = -(-len(chars) // COLS); TW, TH = 512, 512
    assert R * CH <= TH and max(g[0] for g in gs.values()) <= CW
    at = [[(0, 0, 0, 0)] * TW for _ in range(TH)]
    for i, c in enumerate(chars):
        ox, oy = i % COLS * CW, i // COLS * CH
        for y, r in enumerate(gs[c][1]):
            for x, (v, a) in enumerate(r): at[oy + y][ox + x] = (v, v, v, a)
    png('src/main/resources/assets/cobblemon_ultimate_notifier/textures/gui/biome_font.png', at)
    esc = ''.join('\\u%04x' % ord(c) for c in chars)
    open('src/main/java/io/github/zomotsu/ultimatenotifier/BiomeFont.java', 'w', encoding='utf-8', newline='\n').write(f'''package io.github.zomotsu.ultimatenotifier;

import net.minecraft.resources.ResourceLocation;

/** Letters of the biome list. Generated by tools/font.py, do not edit. Sizes are texels of the atlas. */
final class BiomeFont {{
    static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "textures/gui/biome_font.png");
    static final int TEXTURE_SIZE = {TW};
    static final int CELL_WIDTH = {CW};
    static final int HEIGHT = {CH};
    static final int COLUMNS = {COLS};
    /** The black outline around a letter; neighbours share it. */
    static final int OUTLINE = {OUT};
    static final int SPACE = {3 * K};
    private static final String CHARS = "{esc}";
    private static final int[] WIDTHS = {{{', '.join(str(gs[c][0]) for c in chars)}}};

    private BiomeFont() {{
    }}

    /** Number of the letter in the atlas, -1 when there is none. */
    static int index(char letter) {{
        return CHARS.indexOf(letter);
    }}

    static int width(int index) {{
        return WIDTHS[index];
    }}
}}
''')
    if len(sys.argv) > 1:
        bg = (110, 150, 190, 255); rows = []
        for text, col in (("ЛАТИОС • ЗЕРНЕАС • ИВЕЛЬТАЛ • ЖИРАЧИ", (238,135,190)), ("ЧИ-Ю • ЙЦЩШ • ЭЮЯЫЪЬ • ФЁДОР 0123456789", (235,130,60)), ("HO-OH • XERNEAS • TAPU LELE • WMNQKG", (14,180,210))):
            line = [[bg] * 1500 for _ in range(CH + 8)]; x0 = 8
            for c in text:
                if c == ' ': x0 += 3 * K; continue
                w, im = gs[c]
                for y in range(CH):
                    for x in range(w):
                        v, a = im[y][x]
                        if a: line[y + 4][x0 + x] = tuple(v * k // 255 for k in col) + (255,)
                x0 += w - OUT
            rows += line
        png(sys.argv[1], rows)
main()
