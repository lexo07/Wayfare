"""Three loose sheets. The long edge of every inventory sprite follows the Order Ticket."""
from math import hypot

# Vanilla paper face and graphite shadows. Only the handled parts are warm.
palette = dict(
    b='878787', s='aeaeae', t='c1c1c1', k='d6d6d6', o='e9eaeb', p='fcfcf2',
    w='fffffb', f='f9f8ed', g='f5f3e6', h='efecdb', j='e8e2ce', u='e1d7be',
    l='d6c7ac', c='c7b69e', d='b4a591', e='978b7e', n='756f69', a='f2f2e9',
    i='deddd4', r='cdcac0', v='bfbab0', z='fafbf1',
    m='86786f', q='989fa5', x='aa9a83',
)

icons = {
    'errand_note': [
        '.....sss........',
        '....swwpsss.....',
        '....swppwwws....',
        '....swppppokr...',
        '...swpnstpvob...',
        '...swppppktvb...',
        '...swstpppphb...',
        '..swpppsstplb...',
        '..shppppppgb....',
        '..shpsstpphb....',
        '.shppppstgjb....',
        '.shhppppphe.....',
        '..cuhppgple.....',
        '..dedujjue......',
        '....eeelce......',
        '.......ee.......',
    ],
    'creased_note': [
        '.......ss.......',
        '......swpsss....',
        '.....swpppwwsd..',
        '....skkopppghud.',
        '...swwdbpppghjd.',
        '...sttopppqpgjd.',
        '...swpbqqppgjb..',
        '..swppppppgjub..',
        '..sjpopbqpppjb..',
        '..swpgppptplb...',
        '.swbqqohhhjub...',
        '.shpppqpqjge....',
        '.sjgppppphe.....',
        '..eecljjpue.....',
        '.....eeuce......',
        '.......ee.......',
    ],
    'worn_note': [
        '.....ddd........',
        '....dghjdd......',
        '....dwpghjddd...',
        '....cwpptpphje..',
        '...dhgpppxhjue..',
        '...dwpxpppgle...',
        '...dpmpxppgue...',
        '..dhgpppmxgje...',
        '..djgmpppphle...',
        '..dhppxxppue....',
        '.dwhpgpmmjle....',
        '..dwccpghue.....',
        '...dltphgle.....',
        '....edluhce.....',
        '......eclc......',
        '.......ee.......',
    ],
}

W, H = 82, 97


def runs(*steps):
    """Hand-placed changes to the torn edge, indexed by the last row/column of each run."""
    a = []
    for stop, value in steps:
        assert len(a) < stop
        a.extend([value] * (stop - len(a)))
    return a


# Edge profiles, folds and patches of discoloration. The thin parts break at the old folds.
patterns = {
    'errand_note': (
        runs((8,4),(14,3),(16,4),(24,3),(37,2),(44,3),(47,2),(57,2),(59,3),(82,2)),
        runs((11,4),(15,3),(21,2),(26,3),(29,4),(31,3),(39,2),(48,2),(49,3),(56,3),
             (64,2),(70,3),(72,2),(82,3)),
        runs((12,3),(27,2),(32,3),(46,2),(47,4),(49,6),(50,5),(52,3),(62,2),(73,1),
             (81,2),(90,3),(97,4)),
        runs((25,2),(32,1),(41,2),(48,2),(50,3),(55,2),(63,2),(77,1),(81,2),(90,2),(97,3)),
        # Horizontal reach, vertical reach, fold location.
        (16,11,'tr'),
        [(2,92,29,21,5.6),(14,96,25,9,2.8),(19,5,11,8,2.1),(6,48,12,12,2.8),
         (80,51,8,19,2.2),(75,87,12,10,2.1),(69,8,16,12,1.9)]),
    'creased_note': (
        runs((22,3),(28,2),(35,3),(44,2),(51,3),(55,2),(61,3),(63,5),(65,4),(69,3),(82,4)),
        runs((8,3),(17,2),(26,3),(28,4),(29,5),(31,4),(38,3),(54,2),(64,3),(68,2),(77,3),(82,4)),
        runs((28,2),(32,3),(34,5),(35,4),(38,3),(53,2),(63,1),(67,2),(69,3),(71,2),
             (75,1),(88,2),(97,3)),
        runs((13,3),(24,2),(31,1),(41,2),(49,1),(61,2),(63,3),(64,5),(66,6),(67,4),(73,3),
             (89,2),(97,3)),
        (10,15,'tl'),
        [(73,4,23,22,5.6),(83,22,17,17,3.3),(7,17,14,16,1.9),(3,39,8,14,2.9),
         (75,65,14,16,2.8),(27,94,22,11,3.4),(0,91,13,17,2.8),(56,87,9,12,1.9)]),
    'worn_note': (
        runs((11,3),(18,2),(22,3),(27,2),(37,2),(40,4),(42,5),(45,5),(48,4),(58,3),
             (68,4),(73,3),(82,5)),
        runs((24,2),(36,3),(42,4),(47,3),(56,2),(63,3),(64,4),(66,5),(70,4),(74,3),(82,4)),
        runs((11,3),(23,2),(26,3),(29,4),(32,3),(48,2),(56,1),(66,2),(69,4),(72,3),(79,2),(97,2)),
        runs((14,5),(18,4),(21,2),(31,1),(39,2),(50,3),(58,2),(63,2),(80,3),(90,2),(97,4)),
        (17,12,'bl'),
        [(70,4,32,21,5.3),(2,4,24,15,3.7),(4,27,11,17,3.9),(39,6,15,9,3.0),
         (78,78,16,28,4.4),(38,96,26,14,3.5),(2,84,24,22,4.5),(81,44,10,12,2.9)])
}


def sheet(name, reverse=False):
    top, bottom, left, right, (fw,fh,corner), patches = patterns[name]
    assert len(top) == len(bottom) == W and len(left) == len(right) == H
    # Reflect the original corner across the diagonal. Unequal legs put the tip off axis.
    tip_x = 2*fw*fh*fh / (fw*fw + fh*fh)
    tip_y = 2*fh*fw*fw / (fw*fw + fh*fh)

    def edge(x,y):
        dx,dy = W-1-x,H-1-y
        u = (x if 'l' in corner else dx) - 2
        v = (y if 't' in corner else dy) - (3 if corner == 'tl' else 2)
        fold = (u*fh+v*fw-fw*fh) / hypot(fw,fh)
        if name == 'errand_note':
            trim = min(x+y-8, x+dy-15-(x//4)%3, dx+dy-8, dx+dy*2-14)
        elif name == 'creased_note':
            trim = min(dx+y-12, x+dy-7, dx+dy-10, 2*dx+dy-14)
        else:
            trim = min(x+y-8, dx+y-21+(y//3)%3, dx+dy-9)
        margin = min(x-left[y],dx-right[y],y-top[x],dy-bottom[x],trim)
        return margin, fold, u, v

    def pulp(a,b):
        n = a*71 + b*157 + a*b*127 + fw*19
        return (n*n*17 % 97) / 96 - .5

    def age(x,y):
        # Broad warm stains with broken, low-contrast water lines, not a noise filter.
        x += 3*pulp(x//3,y//4) + 1.4*pulp(x,y)
        y += 3*pulp(y//3,x//4) + 1.4*pulp(y,x)
        value = 0
        for a,b,rx,ry,depth in patches:
            distance = ((x-a)/rx)**2 + ((y-b)/ry)**2
            if distance < 1:
                value = max(value, depth*(1-distance))
        if name == 'worn_note':
            cup = hypot(x-70, (y-90)*1.13)
            if cup < 19:
                value = max(value, 2.35 + (1.4 if 16 < cup <= 18 and (x>62 or y>80) else 0))
        return value

    def pixel(x,y):
        dx,dy = W-1-x,H-1-y
        d,fold,u,v = edge(x,y)
        if d < 0 or fold < -.35: return '.'
        # The overhanging tip casts a small, tapered shadow onto the front only.
        if u <= fw+4 and v <= fh+6:
            if fold < .45:return 't' if reverse else 'v'
            if not reverse:
                t = u/fw + v/fh - 1
                a,b = u-tip_x*t, v-tip_y*t
                inner = min(a,b)
                if inner >= -.25:
                    if fold < 1.32:return 'w'
                    if t > .94:return 'c'
                    if inner < .72:return 'i' if t<.82 else 'v'
                    if inner < 1.35:return 'w'
                    if t > .78:return 'j'
                    if t > .52:return 'h'
                    return 'a' if t>.25 else 'o'
                if -.48-1.1*t < inner:return 'v' if t<.75 else 'd'
                if -1.1-1.65*t < inner:return 'r'
                if -1.8-2.35*t < inner:return 'h'
            elif fold<1.9:return 'j'
        stain = age(x,y)
        if d == 0:
            shade = x > 65 or y > 86
            if stain >= 2.8:return 'e' if shade else 'd'
            if stain >= 1.6:return 'd' if shade else 'v'
            return 's' if shade else 't'
        if d == 1:
            if stain>3.2:return 'l'
            if stain>1.6:return 'u'
            return 'i' if y>88 or dx<6 else 'o'
        if d == 2 and stain < 1.5:
            return 'w' if x<9 or y<8 else 'h'

        # Worn seams pick up a little dirt at the exposed ends. They do not cross the ink in dark lines.
        if name == 'errand_note':
            crease = y - (48 if x<24 else 49)
        elif name == 'creased_note':
            crease = y - (33 if y<50 else 66) + (1 if x>50 else 0)
        else:
            crease = x - (41 if y<53 else 42)
        if reverse: crease = -crease
        if crease==0:return 'u' if d<7 else ('j' if d<10 else 'h' if d<16 else 'g')
        if crease==1:return 'h' if d<9 else 'w'
        if abs(crease)<=3 and d<11:stain+=.55
        if d<5:stain+=(5-d)*.51
        if name=='worn_note' and d<14:stain+=.46
        if stain>.5:
            stain += .72*pulp(x,y) + .62*pulp(x//2,y//3)
        if d < 10 and stain>1 and pulp(x,y)>.43:
            stain += 1.1
        if d < 13 and stain<.8 and pulp(x//3,y//2)>.31:
            return 'f'
        tone = 'pzfghjul'
        return tone[max(0,min(len(tone)-1,int(stain*1.44)))]

    art = []
    for y in range(H):
        row = [pixel(x,y) for x in range(W)]
        art.append(row[::-1] if reverse else row)
    return art
