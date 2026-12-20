"""Serving Table. Each character is one texel. The same cut of linen wraps all four faces."""
palette={}
def ramp(keys,colors):
    palette.update(zip(keys,colors.split(),strict=True))
ramp("0123456","67502c 7e6237 967441 9f844d af8f55 b8945f c29d62")  # oak
ramp("abcdefg","553a1f 5a4424 614b2e 70522e 7a5a34 82613a 886539")  # spruce
ramp("uvw","281e0b 382116 4b2b18")
ramp("CDENHL","b69365 d4b47e e3c893 f1dfb1 f9eac6 ebd6a5")
ramp("rRt","87332a a34132 b94d37")
ramp("jklnpP","534541 77645a a79681 c9c2ae f2e8cb fff6dd")
ramp("WXYZQ","47403c 706862 a6a19a cdcac2 f0ece1")

# A continuous apron under the counter, with no recessed handle.
edge=[
    'dg655566666556gd',
    'ae444334444354ea',
    'bf322223332222fb',
    'agfedddccdddefga',
]
shelf=[
    'cevvvvuuuvvvvveb',
    'dfuvuuuuuuuuvufc',
    'aeuuuuuuvvuuuuga',
    'benPPppnuuuvuufb',
    'dfvkllkjjuvuuuec',
    'cgnpPpnnunPPpnda',
    'aevkllkjjklnkjfb',
    'bfnPPppnjnPppnge',
    'dgukllkjvukkuuec',
    'ce655445665554fb',
    'af433334444333ea',
    'bcaabbbaaabbaaca',
]
utensils=[
    'ce122111211221eb',
    'df45Zb4554Z4Y4fc',
    'ae4QZYb434QbZbga',
    'be2ZYXv101ZYXvfb',
    'df5XYWv555XYWvec',
    'cg44Yw34444Yw4da',
    'ae43Zw43344Zw3fb',
    'bf11Yv00111Yv1ge',
    'dg65Zw66556Zw5ec',
    'ce54Xw54444Xw3fb',
    'af344333444433ea',
    'bcaabbbaaabbaaca',
]
back=[
    'ce122111211221eb',
    'df455445544545fc',
    'ae455543334445ga',
    'be111021110011fb',
    'df566665556666ec',
    'cg444333444455da',
    'ae433343344433fb',
    'bf110101110111ge',
    'dg655666556655ec',
    'ce544454444453fb',
    'af344333444433ea',
    'bcaabbbaaabbaaca',
]
# Long, low-contrast folds rather than single speckled pixels.
folds=[
    'LLLLLLNNNNLLLLLL',
    'LLLLNNHHHNNNLLLL',
    'LLLLNNNHNNNNLLLL',
    'LLLNNNNNNNLNNLLL',
    'LLNHNNNNNLLNNNLL',
    'LNNHHNNNNNNNNNNL',
    'LNNNNNNNNNNNNHNL',
    'NNNNNNNNNNNNHHNN',
    'NNLNNNNNNNNNNNNN',
    'LNLNNNNNNNNNNNNL',
    'LNNNNNNNNNNLLNNL',
    'LLNNNNNHNNNNLNLL',
    'LLLNNNHHNNNNNLLL',
    'LLLLNNNNNNNNLLLL',
    'LLLLLNNLLNNLLLLL',
    'LLLLLLNNNNLLLLLL',
]
def linen(x,y,wood):
    d=(abs(2*x-15)+abs(2*y-15))//2
    if y<0:
        if d>11:return wood
        return 'C' if d==11 else 'r' if d==10 else 'D' if d==9 else 'E'
    if d>11:return wood
    if d==11:return 'D'
    if d==10:return 't' if x+y<8 else 'R'
    if d==9:return 'E'
    return folds[y][x]

# Four oak boards, lit on their upper edge, with a spruce rail.
wood=[
    'aegggggffgggggea',
    'e56665555666665e',
    'g55444555554445g',
    'g44455444444554g',
    'f33322233332223f',
    'g66555666655566g',
    'g45555444455555g',
    'f44444455554444f',
    'f32233322223332f',
    'g55666655556666g',
    'g55544455554445g',
    'f44445554445554f',
    'g33222233332233g',
    'g56666555556665g',
    'e54455554444555e',
    'aeggggffggggggea',
]

def drape(boards):
    rows=edge+boards
    assert len(rows)==16 and all(len(row)==16 for row in rows)
    return [''.join(linen(x,-1-y,wood) for x,wood in enumerate(row)) for y,row in enumerate(rows)]

faces={'top':[''.join(linen(x,y,c) for x,c in enumerate(row)) for y,row in enumerate(wood)],
       'bare_top':wood}
for side,boards in [('front',shelf),('side',utensils),('back',back)]:
    faces[side]=drape(boards)
    faces['bare_'+side]=edge+boards
    assert [sum(c in 'CDrE' for c in row) for row in faces[side][:4]]==[6,4,2,0]
