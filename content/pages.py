# Source material for the optional branches of the native RPG Dialogue conversations.
def pages(lang,groups,dialogue,put,d,tr,value,answer,branch,root):
    def option(field,action):
        o=answer(tr('say'),action)
        o['with']=[value(field)]
        return o
    def link(field,page):
        o=branch(tr('say'),page)
        o['with']=[value(field)]
        return o
    def when(entry,key):
        entry['requires']=[dict(condition='wayfare:conversation',when=key)]
        return entry
    def bond(label,action,minimum):
        entry=option('label',action) if label is None else answer(label,action)
        entry['requires']=[dict(condition='wayfare:bond',minimum=minimum)]
        return entry
    def words(key,label,op):
        lang['wayfare.choice.'+key]=label
        return op(tr('choice.'+key),key)
    def go(key,label):return words(key,label,branch)
    def do(key,label):return words(key,label,answer)
    give=answer(tr('give'),'give')
    give['with']=[value('dish')]
    when(give,'socialOrder')
    accept=when(do('accept',"I'll get started."),'newOrder')
    refuse=when(do('refuse','No, thank you.'),'socialOrder')
    sorry=when(do('sorry',"Sorry, I can't make that today."),'socialOrder')
    lang['wayfare.choice.order']='About your order…'
    lang['wayfare.dropin.back']='What else is new?'
    back=link('backLabel','order')
    visit=when(go('directions','Wait, follow or swap meals…'),'socialOrder')
    pay=when(go('pay','What did you bring?'),'socialOrder')
    hello=when(do('socialHello',"I'm glad you came."),'socialHello')
    gift=when(option('snackAsk','socialGift'),'socialGift')
    share=when(branch('Can I tell you about my day?','listen'),'socialListen')
    stay=when(do('socialStay','Stay here with me for a bit?'),'socialStay')
    bye=when(do('socialBye',"See you next time."),'socialBye')
    moment=bond(None,'moment',3)
    invite=bond('Bring a friend next time?', 'invite',5)
    trade=when(option('trade','bargain'),'swap')
    chat=when(option('chatLabel','chat'),'chat')
    recall=when(option('later','recall'),'remember')
    story=when(option('topic','memory'),'story')
    lang['wayfare.choice.company']='How have you been?'
    company=when(link('companyLabel','company'),'chatty')
    delayed=when(do('delayed',"Sorry, I thought I'd be done by now."),'delayed')
    check=when(go('check','About the other day…'),'check')
    listen=when(go('listen','Can I tell you something?'),'listen')
    friend=when(option('friendLabel','friend'),'friend')
    news=when(link('newsAsk','news'),'news')
    regards=when(option('passHello','passHello'),'passHello')
    dialogue('pass_hello','heardHello',[back,chat,company,give,accept])
    quiet=when(do('silence','Can we just be quiet for a bit?'),'quiet')
    speak=when(do('speak',"I'm up for a chat now."),'speak')
    peace=when(do('peace','Are we okay after last time?'),'peace')
    apology=when(do('apology',"I'm sorry. That was unfair."),'apologize')
    reunion=when(do('reunion',"It's been a while. I missed you."),'absence')
    meal=when(link('mealLabel','meal'),'meal')
    goodbye={'label':tr('say'),'with':[value('goodbye')]}
    parting=link('parting','farewell')
    # The first two actions always stay within easy reach. Extra subjects live off the order page.
    offer=when(do('tasteOffer','Can I surprise you instead?'),'tasteOffer')
    likes=when(go('preferences','Any foods you love or dislike?'),'tasteLikes')
    remember_meal=when(option('tasteRecall','tasteMemory'),'tasteMemory')
    dialogue('surprise','tasteOffer',[when(option('tasteGive','tasteGive'),'tasteGive'),likes,back])
    dialogue('preferences','tasteLikes',[offer,back,company])
    dialogue('memorable','tasteMemory',[likes,back,company])
    lang['wayfare.dropin.thanks']="Thank you, %s."
    dialogue('drop_in_gift','snack',[link('snackThanks','drop_in_thanks'),back,chat,company,stay,bye])
    dialogue('drop_in_thanks','welcome',[chat,share,company,stay,bye,back])
    dialogue('order','order',[give,accept,gift,hello,share,apology,delayed,recall,friend,regards,news,story,chat,company,stay,bye,offer,pay,visit,sorry,refuse])
    dialogue('delayed','delayed',[give,back,sorry,quiet])
    dialogue('news','newsAbout',[when(do('newsSeen',"We caught up recently."),'newsSeen'),
        do('newsHello',"I'll say hi for you next time."),back])
    dialogue('news_answer','newsAnswer',[company,back,give,accept])
    dialogue('company','company',[peace,reunion,check,friend,regards,news,listen,quiet,speak,moment,remember_meal,meal,likes,invite,back])
    dialogue('listen','listen',[do('worn',"Today's been a lot."),do('good','Something went right today!'),
        when(do('miss','I miss somebody.'),'personal'),when(do('worry',"I'm scared I'll mess something up."),'personal'),
        do('small',"I didn't do much today."),quiet,back])
    dialogue('listening','listening',[quiet,back,accept,give])
    dialogue('quiet','quietReply',[back,accept,give,{'label':"I'll get back to it."}])
    dialogue('check','check',[option('check1','check1'),option('check2','check2'),back])
    dialogue('checking','checking',[quiet,company,back,accept,give])
    dialogue('friend','friendStory',[link('friendQuestion','friend_reply'),back])
    dialogue('friend_reply','friendReply',[friend,company,back,give,accept])
    dialogue('reunion','reunion',[when(go('frog','Was it the frog?'),'frog'),chat,moment,back])
    for name in ('frog','meal','peace'):
        dialogue(name,name,[chat,company,back,give,accept])
    def aside(key,text,choices):
        lang['wayfare.aside.'+key]=text
        put(d+'dialogues/'+key,dict(pages=[tr('aside.'+key)],choices=choices))
    slept=when(go('slept','I slept right through it.'),'breakfast')
    forgot=when(go('forgot',"I can't remember!"),'breakfast')
    toast=when(go('toast','Just a bit of bread.'),'breakfast')
    chapters=[when(option('replyTo'+str(i),'chapter'+str(i)),'chapter') for i in (1,2)]
    dialogue('chapter','response',[back,chat,recall,company,give,accept])
    dialogue('paused_story','paused',[when(option('resume','resume'),'unfinished'),back,company,give,accept])
    dialogue('resumed_story','resumed',[back,chat,recall,company,give,accept])
    dialogue('next_chapter','return',[*chapters,back,company,give,accept])
    dialogue('last_time','return',[slept,forgot,toast,chat,recall,company,back,give,accept])
    aside('slept',"Oh, to pull the covers over my head and get another hour. That counts. Tell me about that.",[back,chat,give,accept])
    aside('forgot',"Good. That means it was a nice ordinary morning. That's the sort I miss.",[back,chat,give,accept])
    aside('toast',"A heel of bread on my way out the door. That was me most mornings. Thanks for telling me.",[back,chat,give,accept])
    dialogue('moment','prompt',[option('pick1','pick1'),option('pick2','pick2'),back])
    dialogue('shared','answer',[invite,back,give,accept,visit])
    dialogue('invited','invite',[back,give,accept,visit])
    dialogue('directions','directions',[do('follow','Follow me.'),do('stay','Wait right here.'),trade,quiet,speak,back,sorry])
    dialogue('story','story',[chat,moment,invite,back,pay,visit,give])
    dialogue('chat','chat',[option('choice1','warm'),option('choice2','joke'),option('choice3','brusque'),back])
    dialogue('reaction','reply',[when(option('followup','more'),'continue'),back,company,pay,give,accept,visit,sorry])
    dialogue('more','ending',[back,company,moment,invite,give,accept,pay,visit])
    dialogue('hurt','reply',[apology,back,pay,accept,give,sorry])
    dialogue('pay','pay',[back,give,accept,visit,sorry])
    recipe=when(go('recipe','Someone I miss taught me this recipe.'),'recipe')
    later=go('another_time','Maybe another time.')
    aside('recipe','Would you like to tell me about them?',[go('measures','They never measured anything.'),go('together','We always cooked together.'),later])
    aside('measures','Oh, I know a cook like that. How much was “a little”?',[go('handful','A whole handful.'),go('taste_test','Until it tasted right.'),later])
    aside('handful',"Funny what you remember. I can still see my mum's hands when I make bread.",[goodbye,parting])
    aside('taste_test',"My dad used to make me taste the soup. He'd let me decide when it was ready. I loved that.",[goodbye,parting])
    aside('together',"I bet you knew each other's next move. I still step to one side to let my mum get at the flour.",[goodbye,parting])
    aside('another_time',"Of course. I'm glad I got to try it.",[goodbye])
    dialogue('thanks','thanks',[goodbye,go('taste','How was the food?'),parting,recipe])
    dialogue('taste','taste',[goodbye,parting])
    dialogue('farewell','farewell',[goodbye])
    dialogue('missing','missing',[back,accept,trade,sorry,refuse])
    put(d+'dialogue_choices/kitchen',{'into':['rpg_villagers:business'],'priority':-10,'choices':[branch("Any news from the village?",'village')]})
    other=branch("What else have you heard?",'village')
    done=dict(label='See you around.')
    # RPG Villagers registers at priority 0. Use the native, lower-priority binding when
    # it's absent. Leave a slot for RPG Errands between the vanilla trades and gossip.
    put(d+'dialogue_speakers/village',dict(entity='minecraft:villager',dialogue='wayfare:village_hello',priority=-850))
    trade_button=dict(label="Let's trade.", requires=[dict(condition='rpg_dialogue:has_trades')],
                      actions=[dict(type='rpg_dialogue:open_trades')])
    def favor(field,verb):
        return when(answer(tr('errands.'+field),'favor'+verb),'favor'+verb)
    memory_note=when(branch("Show the crossed-out note.",'memory_note'),'memoryNote')
    dialogue('memory_note','memoryNote',[when(link('memoryNoteAsk','memory_end'),'memoryNote'),dict(label="I'll keep it safe.")])
    dialogue('memory_end','memoryNoteEnd',[dict(label='Thanks for telling me.')])
    favors=[memory_note,when(option('favorTell','favorTell'),'favorTell'), favor('replace','Replace'), favor('active','Active'),
            favor('later','Later'),favor('offer','Offer')]
    village_chat=when(option('topic','localchat'),'resident')
    dialogue('village_hello','village',[trade_button,dict(slot='rpg_errands:business'),
        *favors,village_chat,branch('Any more news?','village_hello'),done])
    dialogue('village','village',[*favors,village_chat,other,dict(label='Back to our conversation.',actions=[dict(type='rpg_dialogue:go_back')]),done])
    dialogue('favor_offer','favorOffer',[favor('accept','Accept'),favor('decline','Decline'),done])
    dialogue('favor_replaced','favorResult',[favor('active','Active'),dict(label=tr('errands.thanks'))])
    dialogue('favor_detail','favorActive',[when(option('favorFinish','favorFinish'),'favorFinish'),
        dict(label=tr('errands.keep')),favor('cancel','Cancel')])
    dialogue('favor_check','favorCheck',[dict(label=tr('errands.keep')),favor('confirm','Confirm')])
    dialogue('favor_result','favorResult',[done])
    for i,s in enumerate([
        "I lost a tooth yesterday. Want to see the gap?",
        "I'm counting clouds. See that little one? I think it used to be part of a bigger one.",
        "Do you ever run so fast you feel like your feet might leave the ground? I did today.",
        "I'm looking for a flower nobody's ever seen before. How will I know if I've found it?",
        "I can read my own name now. Even when somebody writes it really small.",
        "Do you know how to whistle? I can do it if I breathe in. Listen!",
        "My friend and I made up a game. We're still working out who won.",
        "I saw a chicken take a dust bath. I tried it too. I think I'll stick to water.",
        "If you see a spider, can you tell it I got my string back? I think it was worried.",
        "I'm trying to stay awake long enough to see the stars. I missed them last time.",
        "I picked a flower for my friend. Then I picked one for me so they wouldn't miss each other.",
        "I know a shortcut. It takes longer, but you see a lot more frogs."
    ]): lang['wayfare.village.young.'+str(i)]=s
    dialogue('neighbor','question',[option('choice'+str(i),'local'+str(i)) for i in range(1,4)]+[other])
    dialogue('localreply','reply',[other,done])
    for prefix in ('','watch_'):
        dialogue(prefix+'street','question',[option('choice1','local1'),option('choice2','local2'),done])
        aside(prefix+('local_rest' if not prefix else 'rest'),"Let's catch up a bit later. I've got a few things to do.",[done])
    dialogue('followup','then',[option('topic','localchat'),other,done])
    lang.update({'wayfare.local.ask':"What's on your mind?", 'wayfare.local.next':"What else is going on?",
                 'wayfare.local.later':"How did it turn out?"})
    first=groups('neighbors.txt')
    later=groups('local_life.txt')
    assert set(later)==set(first)==set(groups('village.txt'))
    def neighborhood(prefix,episode):
        fields=['question']+[f'{what}{i}' for i in range(1,4) for what in ('choice','reply','then')]
        for k,line in zip(fields,episode.split('|'),strict=True):
            assert line and line.strip()==line and len(line)<=(42 if k.startswith('choice') else 125),(prefix,k,line)
            lang[f'wayfare.neighbor.{prefix}.{k}']=line
    for job,(intro,) in first.items():
        neighborhood(job,intro)
        assert len(later[job])==2
        for i,episode in enumerate(later[job],1):neighborhood(f'{job}.{i}',episode)
    tales=groups('crossroads.txt')['common']
    assert len(tales)==28
    for i,episode in enumerate(tales):neighborhood(f'common.{i}',episode)
    young=groups('young.txt')['young']
    assert len(young)==24
    for i,episode in enumerate(young):neighborhood(f'young.{i}',episode)
    lang['wayfare.local.young']="What have you been up to?"
    watch=groups('watch.txt')
    on_duty=groups('watch_stories.txt')
    assert set(watch)==set('kind quiet proper stern keen wry'.split())==set(on_duty)-{'common'}
    for role,lines in watch.items():
        lengths=dict(hello=5,escort=3,patrol=3,leave=3,duty=3,walking=2,posted=2,busy=2,hurt=2,
                     taken=2,hero=2,distrust=2)
        for line in lines:
            name,*variants=line.split('|')
            assert len(variants)==len(set(variants))==lengths.pop(name),(role,name)
            for i,s in enumerate(variants):
                assert s and len(s)<=118 and s.strip()==s and '%' not in s,(role,name,s)
                lang[f'wayfare.watch.{role}.{name}.{i}']=s
        assert not lengths
    for voice,rows in on_duty.items():
        assert len(rows)==(28 if voice=='common' else 6),(voice,len(rows))
        for i,episode in enumerate(rows):neighborhood(f'watch.{voice}.{i}',episode)
    lang['wayfare.local.watch']="How's your shift going?"
    from neighborhood import neighborhood_stories
    neighborhood_stories(lang, groups, set(first), set(watch))
    guard_back=branch("Can I ask you something?",'watch')
    help_requests=[when(do(key,label),key) for key,label in [
        ('watchEscort','Walk with me and watch my back?'),
        ('watchPatrol','Could you guard this spot?'),
        ('watchLeave',"I'll be fine from here. Thank you.")]]
    dialogue('watch','watchHello',[option('topic','localchat'),*help_requests,*favors,done])
    dialogue('watch_reply','watchReply',[done,guard_back])
    dialogue('watch_neighbor','question',[option('choice'+str(i),'local'+str(i)) for i in range(1,4)]+[guard_back,done])
    dialogue('watch_localreply','reply',[guard_back,done])
    dialogue('watch_followup','then',[option('topic','localchat'),guard_back,done])
    for kind,line in {
        'wolf':"I brought this back from the hunt. Want to trade?",
        'cat':"I picked this out for you. Will it do?",
        'fox':"I dug this up from my winter stash. I remembered the spot this time!",
        'zombie':"Found this on the road. I even brushed the dirt off for you.",
        'skeleton':"I shook out my quiver. There's a little more in there than I thought.",
        'creeper':"I found this down in the caves. Here, you can keep it.",
        'villager':"This is what I put aside at the market this morning.",
        'pig':"A little something from my last dig around the garden.",
        'cow':"I brought you something from the farm in exchange.",
        'rabbit':"I tucked these treasures away under the garden gate.",
        'sheep':"A fair trade from our little hillside flock.",
        'chicken':"I've been collecting things in a corner of the coop."
    }.items():lang['wayfare.gift.'+kind]=line
    lang.update({'wayfare.cuddle.cat':"I'll save you a spot in the sun.",'wayfare.cuddle.wolf':"I'll bring my stick. Can we play after we eat?",'wayfare.cuddle.pet':"Stay with me a little longer?"})
