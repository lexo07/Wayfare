"""Compile complete stories with stable keys for each side of the conversation."""
import re

INTERESTS = {'birding','baking','mapping','gardening','collecting','music'}
SCENES = {'any','visitor','home','rain','storm','snow','warm','spring','summer','autumn','winter',
          'night','day','morning','line','alone','away','introduced','usual','quiet','late','before','frog',
          'group','wet','dry','dusk','hungry','rested'}
FLAGS = {'snub','quiet1','quiet2','quiet3','special','meal','opening','note1','note2','close1','close2','serial'}


def compile_book(root, groups, moods, lang):
    index = {}
    kinds = set(groups('stories.txt'))
    voices = kinds | set(moods) | INTERESTS | {'all'} | {f'{k}+{m}' for k in kinds for m in moods}

    def register(key, voice, rank, needs, flags):
        assert key not in index and voice in voices and 0 <= rank <= 6, (key,voice,rank)
        assert needs in SCENES and flags <= FLAGS, (key,needs,flags)
        index[key] = ' '.join([key, voice, str(rank), needs, *sorted(flags)])

    # Preserve all old addresses. Old orders and pending follow-ups can outlive a mod update.
    for speaker, rows in groups('tabletalk.txt').items():
        for i in range(len(rows)//4):
            key = f'{speaker}.{i}'
            rank = {'cat.3':2,'wolf.3':2,'rabbit.2':1,'zombie.3':3,'shy.4':1,
                    'rude.4':3,'grand.3':2,'curious.3':3,'neighborly.5':2}.get(key,0)
            flags = set()
            if rows[4*i+3].startswith('!'): flags.add('snub')
            register(key, speaker, rank, 'any', flags)

    def put(key, field, text):
        addr = f'wayfare.talk.{key}.{field}'
        assert addr not in lang and text and text.strip() == text, (key,field,text)
        limit = 42 if field.startswith(('topic','choice','later','followup','replyTo','askAgain')) else 125
        assert len(text) <= limit and '%' not in text.replace('%s',''), (addr,len(text),text)
        lang[addr] = text

    for source in [root/'chats.txt', root/'exchanges.txt', *sorted((root/'conversations').glob('*.txt'))]:
        for section in source.read_text('utf8').strip().split('\n\n'):
            head, first, a, b, third, *extras = section.splitlines()
            key, voice, level, needs, *tags = head.split()
            assert re.fullmatch('[a-z][a-z0-9_]*',key), (source,key)
            flags = set(tags)
            def row(fields, line, branch=''):
                parts = line.split('|')
                assert len(parts) == len(fields.split()), (key,line)
                for name, text in zip(fields.split(),parts):
                    put(key,name+branch,text)
            row('topic chat', first)
            for branch, line in enumerate((a,b),1):
                row('choice reply followup ending later return',line,str(branch))
            row('choice reply',third,'3')
            assert len({line.split('|')[0] for line in (a,b,third)}) == 3, key
            paths = set()
            for extra in extras:
                name, *parts = extra.split('|')
                if re.fullmatch('path[12][12]', name):
                    paths.add(name[4:])
                    row('replyTo response askAgain conclusion', '|'.join(parts), name[4:])
                    continue
                if name == 'opening':
                    for mood, text in zip(moods,parts,strict=True):
                        put(key,'chat.'+mood,lang[f'wayfare.talk.{key}.chat'] if text=='=' else text)
                else:
                    assert name in {'note1','note2','close1','close2'} and len(parts)==1, (key,name)
                    put(key,name,parts[0])
                flags.add(name)
            if paths:
                assert paths == {'11','12','21','22'} and voice in moods, (key,paths)
                assert not any('%' in line for line in section.splitlines()), key
                flags.add('serial')
            register(key,voice,int(level),needs,flags)

    # The shorter versions used by pre-1.7 orders have these translation addresses.
    for voice in sorted(kinds | {'all'}):
        for i in range(24 if voice == 'all' else 5):
            key = f'tale_{voice}_{i}'
            alias = f'wayfare.bag.chat.{i}.' if voice == 'all' else f'wayfare.chat.{voice}.{i}.'
            for field in ('chat','choice1','choice2','choice3','reply1','reply2','reply3'):
                lang[alias + field] = lang[f'wayfare.talk.{key}.{field}']
    return ('\n'.join(index.values())+'\n').encode('utf8')
