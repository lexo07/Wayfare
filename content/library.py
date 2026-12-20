"""Additional English lines. One complete sentence or one linked exchange per entry."""
def expand(lang, root):
    def read(file):
        return [s.strip() for s in (root/(file+'.txt')).read_text('utf8').splitlines() if s.strip()]
    def group(prefix,fields,rows):
        assert len(rows)==24 and len(set(rows))==24,(prefix,len(rows))
        for i,row in enumerate(rows):
            for k,text in zip(fields,row.split('|'),strict=True):
                assert text and len(text)<=140,(prefix,i,k,text)
                lang[f'wayfare.bag.{prefix}.{i}.{k}']=text
    group('chat','chat choice1 reply1 choice2 reply2 choice3 reply3'.split(),read('exchanges'))
    group('moment','label prompt pick1 answer1 pick2 answer2 later later1 later2 closing'.split(),read('bonded'))
    group('topic',['label','story'],read('topics'))
    lines=iter(read('lines'))
    for key,row in zip(lines,lines,strict=True):
        parts=row.split('|')
        assert len(set(parts))==len(parts)==24,(key,len(parts))
        for i,s in enumerate(parts):
            tag=f'wayfare.bag.{key}.{i}'
            assert tag not in lang and len(s)<=100 and s.count('%s')==int(key in ('ask','remind','hungry','recommend','trade','company')),tag
            lang[tag]=s
    tones=iter(read('greetings'))
    roles=set()
    for role in tones:
        assert role not in roles
        roles.add(role)
        for phase in ('new','known','close','full'):
            variants=next(tones).split('|')
            assert len(set(variants))==len(variants)==4,role
            for i,line in enumerate(variants):
                assert len(line)<100 and '%' not in line
                lang[f'wayfare.voice.{role}.{phase}.{i}']=line
    assert roles==set(k.split('.')[2] for k in lang if k.startswith('wayfare.visit.'))|set(k.split('.')[2] for k in lang if k.startswith('wayfare.parting.'))
    for key,rows in [('chat','exchanges'),('moment','bonded'),('topic','topics')]:
        assert len({row.split('|')[0] for row in read(rows)})==24
    for key,value in {
        'polar_bear':"I saved some of my best finds for you.",
        'pet':"I brought something. Can we trade?",
        'traveler':"I've been carrying this for just such an occasion."
    }.items():lang['wayfare.gift.'+key]=value
    for key in ('home','petThanks'):
        lang[f'wayfare.visit.polar_bear.{key}']=lang['wayfare.visit.pet.'+key]
    # None of these trades depend on furniture or buildings at the player's location.
    lang['wayfare.gift.cat']="I picked this out for you. Will it do?"
    lang['wayfare.gift.pig']="I saved my best finds for you."
    lang['wayfare.gift.rabbit']="I've been looking after these. Would you like them?"
    lang['wayfare.gift.chicken']="I picked these out myself. Have a look."
