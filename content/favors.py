"""Check the hand-written errands and publish just their rules to the server."""
import re


def compile_favors(groups, lang):
    sources = groups('favors.txt')
    jobs = set(groups('village.txt'))
    assert set(sources) == jobs | {'watch', 'common', 'legacy'}
    index = []
    names = set()
    for job, rows in sources.items():
        assert len(rows) >= (1 if job == 'legacy' else 3), job
        for line in rows:
            task, kind, target, qty, pay, *speech = line.split('|')
            assert re.fullmatch('[a-z_]+', task) and task not in names, task
            assert kind in {'fetch', 'hunt', 'message'} and 0 < int(pay) <= 16
            assert 0 < int(qty) <= (512 if kind == 'message' else 64)
            names.add(task)
            parts = ['title', 'what', 'ask', 'remind', 'thanks', 'after']
            if kind == 'message':
                assert set(target.split(',')) <= jobs
                parts.extend(['tell', 'reply'])
            else:
                assert re.fullmatch('[a-z_]+', target)
            for k, text in zip(parts, speech, strict=True):
                limit = 24 if k in ['title', 'what'] else 42 if k == 'tell' else 138
                assert text.strip() == text and len(text) <= limit and text and '%' not in text, (task, k, text)
                lang[f'wayfare.favor.{task}.{k}'] = text
            index.append('|'.join([task, job, kind, target, qty, pay]))
    slips = dict(line.split('|', 1) for line in groups('slips.txt')['notes'])
    assert slips.keys() == names, slips.keys() ^ names
    for task, slip in slips.items():
        assert len(slip) <= 146 and slip.count('%s') == int(task not in ('shovel','compass')), (task, slip)
        lang[f'wayfare.favor.{task}.note'] = slip
    lang.update({
        'item.wayfare.errand_note': 'Folded Note',
        'item.wayfare.creased_note': 'Creased Note',
        'item.wayfare.worn_note': 'Worn Note',
        'wayfare.errands.by': 'Note from %s',
        'wayfare.errands.readNote': 'Right-click to unfold.',
        'wayfare.errands.pockets': 'Your pack is full. The note is at your feet.',
        'wayfare.errands.noLetter': 'The ink has faded.',
        'wayfare.errands.flip': 'Drag sideways or click to turn over',
        'wayfare.errands.payOne': "I'll get an emerald.",
        'wayfare.errands.payMany': "I'll get %s emeralds.",
        'wayfare.errands.paid': "I'll get %s emeralds and %s × %s.",
        'wayfare.errands.place': 'Near %s, %s, %s',
        'wayfare.errands.bagNote': "I've got %s of %s.",
        'wayfare.errands.huntNote': '%s down out of %s.',
        'wayfare.errands.report': 'Time to head back.',
        'wayfare.errands.dimension': 'We met in %s.',
        'wayfare.errands.overworld': 'the Overworld',
        'wayfare.errands.the_nether': 'the Nether',
        'wayfare.errands.the_end': 'the End',
        'wayfare.errands.comma': '%s, %s',
        'wayfare.errands.kind': 'Village errand',
        'wayfare.errands.payment': 'Pay · %s emeralds',
        'wayfare.errands.one': 'Pay · 1 emerald',
        'wayfare.errands.bonus': '%s and %s × %s',
        'wayfare.errands.fetch': 'Bring %s × %s',
        'wayfare.errands.hunt': 'Defeat %s × %s',
        'wayfare.errands.speak': 'Find a %s at least %s blocks away.',
        'wayfare.errands.away': 'At least %s blocks away',
        'wayfare.errands.targets': 'Speak to %s',
        'wayfare.errands.or': '%s or %s',
        'wayfare.errands.done': 'Go back to %s.',
        'wayfare.errands.return': 'Return to',
        'wayfare.errands.from': 'Asked by',
        'wayfare.errands.ready': 'Ready to hand in',
        'wayfare.errands.ongoing': 'In progress',
        'wayfare.errands.defeated': 'Defeated  %s / %s',
        'wayfare.errands.packed': 'In your pack  %s / %s',
        'wayfare.errands.offer': 'Could you use a hand?',
        'wayfare.errands.active': 'About that errand…',
        'wayfare.errands.replace': 'I lost your note. Could you write it down again?',
        'wayfare.errands.noRoom': "Your pack's full. Make a little room and I'll write you another.",
        'wayfare.errands.thanks': "Thanks. I'll hang on to this one.",
        'wayfare.errands.replacement.0': "Of course. Here you go. I marked where we met on the back.",
        'wayfare.errands.replacement.1': "Oh, I've done that plenty of times. Here, take this one.",
        'wayfare.errands.replacement.2': "Sure. Give me a second to find my pen… There you go.",
        'wayfare.errands.replacement.kind': "Don't worry about it. Here, I've written it all down again.",
        'wayfare.errands.replacement.quiet': "Here you go. Same as before.",
        'wayfare.errands.replacement.proper': "Certainly. Here's a fresh copy for you.",
        'wayfare.errands.replacement.stern': "Here. Keep this one somewhere safe.",
        'wayfare.errands.replacement.keen': "Sure! Good thing I brought a spare sheet.",
        'wayfare.errands.replacement.wry': "Here. If you find the first one, don't do the job twice.",
        'wayfare.errands.finish': 'I took care of it.',
        'wayfare.errands.bring': 'Give %s × %s',
        'wayfare.errands.accept': "I'll take care of it.",
        'wayfare.errands.decline': "I can't do it today.",
        'wayfare.errands.cancel': "I won't be able to finish.",
        'wayfare.errands.keep': "I'll keep at it.",
        'wayfare.errands.confirm': 'Yes, let someone else take it.',
        'wayfare.errands.check': 'Should I ask someone else, then?',
        'wayfare.errands.full': "You've got plenty on your hands. Come see me when you've finished one of those errands.",
        'wayfare.errands.later': 'How did that errand work out?',
        'wayfare.errands.closed': "That's all taken care of now. Thanks for checking in.",
        'wayfare.errands.added': '%s handed you a note.',
        'wayfare.errands.migrated': 'You have %s notes from earlier errands. Right-click a note to read it.',
        'wayfare.errands.imported': 'You have a note from an earlier errand. Right-click it to read it.',
        'wayfare.errands.giver': 'Villager',
        'wayfare.errands.offerHint': 'Sneak + empty hand',
        'wayfare.errands.wrote': 'Message delivered',
    })
    for who, results in {
        'watch': {
            'yes': ["Good. If anything changes, come find me.", "I'll let the others know you're helping.", "Thanks. Take care out there."],
            'no': ["Fair enough. Safe travels.", "I'll ask around. You've got your own work to do.", "That's all right. I'll manage."],
        },
        'villager': {
            'yes': ["You're a help. I'll be here when you get back.", "Oh, thank you. That'll make things easier.", "I was hoping you'd say yes. Take your time."],
            'no': ["Of course. Thanks for hearing me out.", "That's all right. I'm glad you stopped to chat.", "Don't worry about it. I'll ask around."],
        }
    }.items():
        for k, lines in results.items():
            for i, text in enumerate(lines):
                lang[f'wayfare.errands.{who}.{k}.{i}'] = text
    return ('\n'.join(index) + '\n').encode()
