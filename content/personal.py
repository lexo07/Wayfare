"""Short, voiced exchanges. File order is stable within a subject."""
def compile_personal(groups, lang, moods):
    def deck(filename, category, sizes, args=None):
        roles = groups(filename + '.txt')
        assert set(roles) == set(moods)
        for name, entries in roles.items():
            remaining = sizes.copy()
            for record in entries:
                action, *lines = record.split('|')
                assert len(lines) == len(set(lines)) == remaining.pop(action), (filename, name, action)
                for i, line in enumerate(lines):
                    assert line and len(line) <= 110 and line == line.strip(), (action,line)
                    assert line.count('%s') == (args or {}).get(action, 0), (name,action,line)
                    lang[f'wayfare.{category}.{name}.{action}.{i}'] = line
            assert not remaining, remaining
    deck('preferences','tastes',dict.fromkeys('usual fresh like avoid yes hold surprise fond'.split(),2),
         dict.fromkeys('usual fresh like avoid surprise fond'.split(),1))
    for food, name in zip('onion garlic tomato mushroom beetroot carrot cabbage potato pumpkin egg honey apple salmon pepper cheese spinach cucumber corn ginger leek'.split(),
                          'onions garlic tomatoes mushrooms beetroot carrots cabbage potatoes pumpkin eggs honey apples salmon peppers cheese spinach cucumber corn ginger leeks'.split(),strict=True):
        lang['wayfare.ingredient.'+food] = name
    lang['wayfare.surprise.remember'] = 'Remember my %s?'
    deck('drop_ins','dropin',dict(hello=5,reply=5,call=3,bye=3,stay=2,offer=2,take=2,gift=2,welcome=2,keepsake=2))
    roles=set(groups('stories.txt')) - {'pet'} | {'birding','baking','mapping','gardening','collecting','music'}
    for row in groups('mementos.txt')['gifts']:
        topic,name,*lines=row.split('|')
        roles.remove(topic)
        lang['wayfare.keepsake.'+topic+'.name']=name
        for role,line in zip(moods,lines,strict=True):
            assert 0 < len(line) <= 58 and '%' not in line, (topic,line)
            lang[f'wayfare.keepsake.{topic}.{role}']=line
    assert not roles, roles
