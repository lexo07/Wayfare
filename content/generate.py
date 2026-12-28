"""Generate the data pack, language file and textures from the editable sources."""
from pathlib import Path
import json
import struct
import sys
import zlib

root = Path(__file__).resolve().parent
files = {}


def put(path,obj):
    files[path+'.json']=json.dumps(obj,indent=2,ensure_ascii=False).encode()
files['META-INF/neoforge.mods.toml']=f'''modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
issueTrackerURL="https://github.com/lexo07/Wayfare/issues"

[[mods]]
displayURL="https://github.com/lexo07/Wayfare"
modId="wayfare"
displayName="Wayfare"
authors="Ember & Iron"
description="Cook for passing travelers, make friends with returning guests and help villagers with errands."
version="{sys.argv[2]}"
[[mixins]]
config="wayfare.mixins.json"
'''.encode()
for key,v in [('minecraft','[1.21.1,1.21.2)'),('neoforge','[21.1.244,21.2)'),('rpg_dialogue','[1.1.4,2)'),
              ('rpg_villagers','[1.3.3,2)'),('guardvillagers','[2.4.14,3)')]:
    files['META-INF/neoforge.mods.toml']+=f'''[[dependencies.wayfare]]
modId="{key}"
versionRange="{v}"
type="{'optional' if key in ('rpg_villagers','guardvillagers') else 'required'}"
ordering="AFTER"
side="BOTH"
'''.encode()
files['pack.mcmeta']=b'{"pack":{"pack_format":34,"description":"Wayfare"}}'
put('wayfare.mixins',dict(required=True,package='iron.wayfare.mixin',compatibilityLevel='JAVA_21',mixins=['GuestAI','ContainerLock','GuardEscort','EscortDistance'],client=['PadScene','GuestPortrait'],injectors={'defaultRequire':1}))
a='assets/wayfare/'
d='data/wayfare/'
lang={'block.wayfare.food_stand':'Serving Table','wayfare.say':'%s','wayfare.give':'Give %s','wayfare.remember':'Order: %s','wayfare.hungry':'Any chance of %s today?',
      'wayfare.petpay':"You get my company. And all my attention, for at least a minute.",
      'wayfare.shared':'About what we talked about…','wayfare.resume':'What were you saying?'}
def tr(key):return dict(translate='wayfare.'+key)
def value(name):return dict(value='wayfare:line',part=name)
def branch(label,to):return dict(label=label,actions=[dict(type='rpg_dialogue:open_dialogue',dialogue='wayfare:'+to)])
def answer(label,op):return dict(label=label,actions=[dict(type='wayfare:respond',choice=op)])
def dialogue(name,page,choices):
    assert name == name.lower(), name
    put(d+'dialogues/'+name,{'pages':[tr('say')],'with':[value(page)],'choices':choices})
def groups(name):
    entries={}
    for section in (root/name).read_text(encoding='utf8').strip().split('\n\n'):
        key,*lines=section.strip().splitlines()
        assert key not in entries
        entries[key]=lines
    return entries
moods=['neighborly','shy','grand','rude','curious','dry']
events=set(('ask remind call greet wait follow stay happy huff forgive agree firm no kindbye '
            'plainbye sourbye angry missing timeout thanks pay invite slow late word').split())
calls = groups('calls.txt')
assert set(calls) == set(moods)
occasions = set('snow storm rain spring summer autumn winter wet dry two three with dawn'.split())
for mood, lines in calls.items():
    assert len(lines) == len(occasions) and {row.split('|')[0] for row in lines} == occasions
    for row in lines:
        occasion, line = row.split('|')
        assert 0 < len(line) <= 62 and line.count('%s') == int(occasion == 'with'), (mood, line)
        lang[f'wayfare.arrival.{mood}.{occasion}'] = line

voices=groups('voices.txt')
assert set(voices)==set(moods)
for key,lines in voices.items():
    assert len(lines)==len(events) and {s.split('|')[0] for s in lines}==events,key
    for line in lines:
        part,*versions=line.split('|')
        assert len(versions)==len(set(versions))==3 and all(
            v and v==v.strip() and len(v)<=110 and v.count('%s')==int(part in ('ask','remind'))
            for v in versions), (key,part)
        for i,text in enumerate(versions):lang[f'wayfare.{key}.{part}.{i}']=text
for kind,lines in groups('stories.txt').items():
    assert len(lines)==6,kind
    for mood,text in zip(moods,lines):lang[f'wayfare.story.{kind}.{mood}']=text
v=groups('village.txt')
assert len(v)==15
assert len({s for lines in v.values() for s in lines})==240
for job,lines in v.items():
    assert len(lines)==16,job
    for i,t in enumerate(lines):lang[f'wayfare.village.{job}.{i}']=t
    put(d+'murmurs/kitchen/'+job,dict(speakers=['minecraft:villager'],priority=10,
        requires=[{'condition':'rpg_dialogue:profession','is':['minecraft:'+job]},dict(condition='rpg_dialogue:doing',**{'is':'calm'})],
        lines=[dict(text=tr(f'village.{job}.{i}')) for i in range(0 if job=='nitwit' else 12,16)]))
from pages import pages
pages(lang,groups,dialogue,put,d,tr,value,answer,branch,root)
lang.update({'item.wayfare.order_pad':'Order Ticket','wayfare.empty':'No open orders',
    'wayfare.read':'Right-click to read. Click the arrows to turn pages.','wayfare.full':'Make room in your pack for the Order Ticket.'})
for score,rank in enumerate(['Stranger','Acquaintance','Regular','Friend','Close Friend','Best Friend','Favorite']):
    lang[f'wayfare.friendship.{score}']=rank
from dialogue import friendships
friendships(lang,groups)
from farewells import endings
endings(lang,groups)
from library import expand
expand(lang,root)
from tabletalk import conversations
conversations(lang,groups,moods)
from story_index import compile_book
files['wayfare-stories.txt']=compile_book(root,groups,moods,lang)
from personal import compile_personal
compile_personal(groups, lang, moods)
from companions import compile_pairs
files['wayfare-pairs.txt']=compile_pairs(groups, moods, lang)
from company import compile_company
compile_company(root,groups,moods,lang)
memories = groups('remembrance.txt')['notes']
letters = {row.split('|')[0] for row in groups('slips.txt')['notes']}
seen = set()
for line in memories:
    task, opening, ask, end = line.split('|')
    assert task not in seen and len(ask) <= 42 and max(len(opening),len(end)) <= 122, line
    seen.add(task)
    for field, words in zip(('memoryNote','memoryNoteAsk','memoryNoteEnd'),(opening,ask,end)):
        lang['wayfare.memory.'+task+'.'+field] = words
assert seen == letters | {'padding_other','rattling_other','iron_other','wax_other'}, seen ^ letters
from favors import compile_favors, compile_requests
files['wayfare-favors.txt']=compile_favors(groups,lang)
files['wayfare-requests.txt'], files['wayfare-pay.txt'] = compile_requests(groups, lang)
paper_sounds = {
    'lift': 'Paper rustles',
    'flex': 'Paper crinkles',
    'turn': 'Page turns',
}
put(a+'sounds', {
    'paper.'+name: {
        'subtitle': 'subtitles.wayfare.paper.'+name,
        'sounds': [f'wayfare:paper/{name}1', f'wayfare:paper/{name}2'],
    } for name in paper_sounds
})
for name, caption in paper_sounds.items():
    lang['subtitles.wayfare.paper.'+name] = caption
put(a+'lang/en_us',lang)
put(a+'models/item/order_pad',dict(parent='minecraft:item/generated',textures=dict(layer0='wayfare:item/order_pad')))
put(d+'recipe/order_pad',dict(type='minecraft:crafting_shapeless',category='misc',
    ingredients=[dict(item='minecraft:'+k) for k in ['leather','paper','string']],result=dict(id='wayfare:order_pad',count=1)))
put(d+'advancement/recipes/order_pad',dict(parent='minecraft:recipes/root',criteria=dict(paper=dict(trigger='minecraft:inventory_changed',
    conditions=dict(items=[dict(items='minecraft:paper')]))),rewards=dict(recipes=['wayfare:order_pad'])))
for tag in ['meals','excluded']:put(d+'tags/item/'+tag,dict(replace=False,values=[]))
put(d+'recipe/food_stand',dict(type='minecraft:crafting_shaped',category='building',pattern=['WWW','F F','PPP'],
    key={k:dict(tag='minecraft:'+tag) for k,tag in [('W','wool'),('P','planks'),('F','wooden_fences')]},result=dict(id='wayfare:food_stand',count=1)))
put(d+'advancement/recipes/food_stand',dict(parent='minecraft:recipes/root',criteria=dict(wool=dict(trigger='minecraft:inventory_changed',
    conditions=dict(items=[dict(items='#minecraft:wool')]))),rewards=dict(recipes=['wayfare:food_stand'])))
put(d+'loot_table/blocks/food_stand',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name='wayfare:food_stand')],conditions=[dict(condition='minecraft:survives_explosion')])]))
put('data/minecraft/tags/block/mineable/axe',dict(replace=False,values=['wayfare:food_stand']))
put(a+'models/item/food_stand',dict(parent='wayfare:block/food_stand_bare'))
def png(rows,palette,w=16,h=16):
    assert len(rows)==h and all(len(l)==w for l in rows)
    raw=b''.join(b'\0'+b''.join(bytes.fromhex('00000000' if j=='.' else palette[j]+'ff') for j in row) for row in rows)
    def chunk(k,v):return struct.pack('>I',len(v))+k+v+struct.pack('>I',zlib.crc32(k+v))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>2I5B',w,h,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
files[a+'textures/gui/ink.png']=png(['W'],{'W':'ffffff'},1,1)
# A warm cream slip. The printed rules stay visible even on the most handled corners.
paper=dict(t='ba9265',l='d6b98c',o='e6cfa7',k='f1dfba',p='f6e8c8',u='f9eed2',w='fff6df')
def settings_paper(x,y,width=126,height=88):
    tooth=(0,1,2,2,1,0)[x%6]
    edge=min(y,height-1-y)-tooth
    if edge<0:return '.'
    side=min(x,width-1-x)
    if edge==0:return 'l' if y<height//2 else 't'
    if side==0:return 'l' if x==0 else 't'
    if edge==1:return 'w' if y<height//2 else 'o'
    if side==1:return 'w' if x==1 else 'k'
    grain=(x*7919+y*373+x*y*17)%137
    if min(side,edge)<6 and grain<18:return 'k'
    if grain<3:return 'p'
    if y>height-12:return 'p' if grain>10 else 'k'
    return 'u'

# Pulp in small, connected patches. All shades are matte. The cut and print
# coordinates are shared by every view, including the folded workstation slip.
from scraps import runs
stock = dict(p='f8edcf', u='f4e6c5', k='efddb7', o='ebd7af', s='e5cca2',
             r='e0c698', t='d6b888', i='d6b98c', j='e6cfa7')
left = runs((5,4),(9,2),(14,3),(18,4),(21,2),(36,1),(43,2),(47,1),(60,0),
            (65,1),(67,2),(70,1),(86,0),(89,2),(93,1),(97,2),(104,3),(108,6))
right = runs((5,3),(7,1),(21,0),(26,1),(29,3),(35,2),(39,1),(49,0),(54,1),
             (58,0),(70,1),(74,3),(82,2),(85,4),(87,2),(98,1),(103,3),(108,6))
upper = runs((5,6),(9,4),(17,2),(21,3),(36,1),(42,2),(49,3),(52,2),
             (55,4),(60,2),(66,1),(70,2),(72,4))
lower = runs((4,5),(7,4),(15,2),(20,1),(24,3),(30,2),(41,2),(45,1),(49,3),
             (54,2),(58,3),(64,4),(68,5),(72,6))

def slip(x,y):
    edge = min(y,107-y) - (0,1,2,2,1,0)[x%6]
    if edge < 0: return '.'
    if y in (7,100) and 4<=x<68 and x%4<2 and (y==100 or x<22 or x>=50): return 'i'
    if y==19 and 5<=x<67: return 'i' if x<23 else 'j'
    # A soft deckle, with no continuous highlight or cast shadow.
    pulp = min(x-left[y],71-x-right[y],y-upper[x],107-y-lower[x])
    if edge == 0 or x in (0,71):
        if pulp < -3: return 't'
        return 'r' if pulp < -1 else 's'
    if pulp <= -3: return 's'
    if pulp < 0: return 'o'
    if pulp == 0: return 'k'
    if pulp == 1: return 'u'
    return 'p'

slip_rows=[[slip(x,y) for x in range(72)] for y in range(108)]
# Little streaks of unbleached fibre. Keep contrast low behind the ink.
for x,y,patch in [
    (3,5, 'kkku/ukk'), (16,3, 'ouu/ku'), (37,5,'kuu'), (52,4,'kkk/uu'),
    (8,14,'uuu/uu'), (4,24,'kku/uu'), (57,9,'uu'), (61,12,'ukku/uu'),
    (65,30,'uuk/ku'), (16,29,'uuu'), (36,37,'uu'), (7,42,'kuu'),
    (2,52,'uku/uu'), (52,48,'uu'), (61,56,'ukuu'), (18,61,'uuu'),
    (64,67,'uuu/ukk'), (6,69,'uuu'), (3,74,'kk/kuu'), (35,73,'uu'),
    (55,79,'uuu'), (66,90,'ku/uuu'), (9,91,'kuu/uu'), (3,95,'ooku/kk'),
    (24,99,'ukku'), (49,103,'kkk/oo'), (58,96,'uuu/ukk'), (10,103,'oook/kk'),
    (26,4,'uuu'), (14,11,'ku/uuu'), (27,17,'uuu'), (47,14,'uuku'),
    (48,25,'uu'), (19,32,'ku'), (31,29,'uuu/uu'), (12,35,'uuu'),
    (55,38,'uuk/uu'), (67,44,'kk'), (28,46,'uuu'), (8,54,'kuu'),
    (46,52,'uuku'), (20,60,'u'), (38,66,'uuu/uu'), (12,76,'uk'),
    (49,83,'uu'), (23,85,'uuu'), (5,88,'ukku'), (59,88,'uuk'),
    (31,90,'ukuu'), (43,97,'uu'), (23,105,'kkk'), (66,101,'ko/okk')
]:
    for dy,line in enumerate(patch.split('/')):
        slip_rows[y+dy][x:x+len(line)] = line
files[a+'textures/gui/paper.png']=png(slip_rows,stock,72,108)
files[a+'textures/gui/settings.png']=png([[settings_paper(x,y) for x in range(126)] for y in range(88)],paper,126,88)
# Inventory slip. The writing follows the angle of the flat paper.
ticket=dict(b='6a5b54',s='96877b',t='ac9a8c',k='d3c4ae',o='eddfc6',
            p='fbf1d9',w='fffbea',n='8b7566',r='b24732',R='d46143')
files[a+'textures/item/order_pad.png']=png([
    '.....sss........',
    '....swwwsss.....',
    '....swppwwwsss..',
    '....swRRrppwwpb.',
    '...swppppprppob.',
    '...swpppppppokb.',
    '...swnttppppob..',
    '..swppppnttpob..',
    '..swnttppppokb..',
    '..swppppttpob...',
    '.swnttpppppob...',
    '.swpppntntokb...',
    '.swoooppppob....',
    '..bbbooopkob....',
    '.....bbbooob....',
    '........bbb.....'
],ticket)
from scraps import sheet, icons, palette, W, H
for name, icon in icons.items():
    assert 'item.wayfare.'+name in lang
    put(a+'models/item/'+name,dict(parent='minecraft:item/generated',textures=dict(layer0='wayfare:item/'+name)))
    files[a+'textures/item/'+name+'.png']=png(icon,palette)
    face,back=sheet(name),sheet(name,True)
    assert all((v=='.')==(w=='.') for f,b in zip(face,back) for v,w in zip(f,reversed(b)))
    files[a+'textures/gui/'+name+'.png']=png(face,palette,W,H)
    files[a+'textures/gui/'+name+'_back.png']=png(back,palette,W,H)
# A single opaque cube. The north side is also the side visitors walk up to.
from serving_table import palette,faces
for face,rows in faces.items():
    files[a+'textures/block/serving_table_'+face+'.png']=png(rows,palette)
variants={}
for setting,model,prefix in [('false','food_stand_bare','bare_'),('true','food_stand','')]:
    top,side,front,back=['wayfare:block/serving_table_'+prefix+face for face in ('top','side','front','back')]
    put(a+'models/block/'+model,dict(parent='minecraft:block/cube',textures={
        'particle':side,'up':top,'down':'minecraft:block/oak_planks',
        'north':front,'south':back,'east':side,'west':side}))
    for i,direction in enumerate(['north','east','south','west']):
        variants[f'facing={direction},set={setting}']=dict(model='wayfare:block/'+model,y=i*90)
put(a+'blockstates/food_stand',dict(variants=variants))

out = Path(sys.argv[1])
for name, payload in files.items():
    if name.startswith(d+'dialogues/'):
        for choice in json.loads(payload)['choices']:
            for action in choice.get('actions',[]):
                if action.get('type') == 'rpg_dialogue:open_dialogue' and action['dialogue'].startswith('wayfare:'):
                    assert d+'dialogues/'+action['dialogue'][8:]+'.json' in files, (name,action)
for name, payload in files.items():
    target = out / name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(payload)
