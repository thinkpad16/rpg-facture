import json,sys,os,re,collections,math
items=json.load(open(sys.argv[1],encoding='utf-8'))
dump=[l.rstrip('\n').split('\t') for l in open(sys.argv[2],encoding='utf-8') if not l.startswith('#')]
out=sys.argv[3]
registered={r[0] for r in dump}
recipes={}   # result -> list of raw
for f,v in items.items():
    for rid,r in v['recipes'].items():
        res=r['raw'].get('result')
        rid_=res.get('id') or res.get('item') if isinstance(res,dict) else res
        if rid_: recipes.setdefault(rid_,[]).append(r['raw'])
def ing_id(x):
    if isinstance(x,list): x=x[0]
    return x.get('item') or ('#'+x['tag'] if 'tag' in x else None)
def crafting_counts(raw):
    c=collections.Counter()
    if raw['type']=='minecraft:crafting_shaped':
        for row in raw['pattern']:
            for ch in row:
                if ch!=' ': c[ing_id(raw['key'][ch])]+=1
    elif raw['type']=='minecraft:crafting_shapeless':
        for i in raw['ingredients']: c[ing_id(i)]+=1
    return c
def first(result,typ):
    for r in recipes.get(result,[]):
        if r['type']==typ: return r
    return None
HOT={'minecraft:iron_ingot','minecraft:gold_ingot','minecraft:copper_ingot','minecraft:netherite_ingot','minecraft:netherite_scrap','minecraft:chain','minecraft:iron_nugget','minecraft:gold_nugget'}
OURS={'ruby':'mod_template:sunbrass_ingot','aeternium':'mod_template:verdantite_ingot','aether':'mod_template:astralite_ingot',
      'glacial':'mod_template:glacite_ingot','elder_guardian':'mod_template:verdantite_ingot','wither':'mod_template:astralite_ingot','ender_dragon':'mod_template:draconite_ingot'}
BOSS_LEVEL={'glacial':75,'elder_guardian':80,'wither':85,'ender_dragon':90}
TOP_LEVEL={'ruby':60,'aeternium':65,'aether':70}
FAMILIES={'paladins':['claymore','great_hammer','mace','kite_shield'],'rogues':['dagger','sickle','double_axe','glaive'],
          'berserker_rpg':['berserker_axe'],'forcemaster_rpg':['knuckle'],'bards_rpg':['rapier'],'archers':['spear']}
BOSS_NS={'paladins':'lne_paladins','rogues':'lne_rogues','archers':'lne_archers','berserker_rpg':'berserker_rpg','forcemaster_rpg':'forcemaster_rpg','bards_rpg':'bards_rpg'}
recs=[]
def split(counts):
    hot=[(k,v) for k,v in counts.items() if k in HOT]
    hot.sort(key=lambda kv:-kv[1])
    metal=hot[0] if hot else None
    parts=[(k,v) for k,v in counts.items() if not metal or k!=metal[0]]
    return metal,parts
def emit(result,metal,parts,base,tier,level,strikes,kind):
    if result not in registered: return
    for p,_ in parts:
        if not p.startswith('#') and p not in registered and not p.startswith('minecraft:') and p.split(':')[0] not in ('mrpg_lib','armory_rpgs','loot_n_explore','mod_template'):
            pass
    recs.append({'result':result,'kind':kind,'tier':tier,'level':level,'strikes':strikes,
                 'metal':{'item':metal[0],'count':metal[1]},
                 'base':base,'parts':[{'item':k,'count':v} for k,v in parts if k]})
def wstrikes(tier,n): return min(12,3+tier+(1 if n>=4 else 0))
# ---- weapons
for ns,fams in FAMILIES.items():
    for fam in fams:
        iron=f'{ns}:iron_{fam}'
        ic=crafting_counts(first(iron,'minecraft:crafting_shaped') or first(iron,'minecraft:crafting_shapeless') or {'type':''})
        n=ic.get('minecraft:iron_ingot',0) or 2
        kind='shield' if 'shield' in fam else 'weapon'
        for mat in ('iron','golden'):
            res=f'{ns}:{mat}_{fam}'
            r=first(res,'minecraft:crafting_shaped') or first(res,'minecraft:crafting_shapeless')
            if not r: continue
            metal,parts=split(crafting_counts(r))
            if not metal: continue
            lvl=0 if n<=2 else (5 if n<=4 else 10)
            if mat=='golden': lvl+=5
            emit(res,metal,parts,None,2,lvl,wstrikes(2,n),kind)
        res=f'{ns}:diamond_{fam}'
        r=first(res,'minecraft:crafting_shaped') or first(res,'minecraft:crafting_shapeless')
        if r:
            c=crafting_counts(r)
            gems=[(k,v) for k,v in c.items() if k not in HOT and k not in ic]
            emit(res,('minecraft:iron_ingot',1),gems,iron,3,20+(5 if n>=4 else 0),wstrikes(3,n),kind)
        res=f'{ns}:netherite_{fam}'
        r=first(res,'minecraft:smithing_transform')
        if r:
            emit(res,('minecraft:netherite_ingot',1),[(ing_id(r['template']),1)],ing_id(r['base']),4,40+(5 if n>=4 else 0),wstrikes(4,n),kind)
        for mat,metal in OURS.items():
            for bns in {ns,BOSS_NS[ns]}:
                res=f'{bns}:{mat}_{fam}'
                if res not in registered: continue
                base=f'{ns}:netherite_{fam}'
                parts=[]
                if mat in BOSS_LEVEL:
                    r=first(res,'minecraft:smithing_transform')
                    if not r: continue
                    base=ing_id(r['base']); parts=[(ing_id(r['template']),1),(ing_id(r['addition']),1)]
                    lvl=BOSS_LEVEL[mat]; cnt=max(1,math.ceil(n/2))
                else:
                    lvl=TOP_LEVEL[mat]; cnt=n
                emit(res,(metal,cnt),parts,base,5,lvl,wstrikes(5,n)+(1 if mat in BOSS_LEVEL else 0),kind)
# loot_n_explore boss swords/axes/maces/shields from vanilla netherite
for res in sorted(registered):
    m=re.match(r'loot_n_explore:(glacial|elder_guardian|wither|ender_dragon)_(sword|axe|mace|shield)$',res)
    if m:
        r=first(res,'minecraft:smithing_transform')
        if not r: continue
        n={'sword':2,'axe':3,'mace':2,'shield':2}[m.group(2)]
        emit(res,(OURS[m.group(1)],max(1,math.ceil(n/2))),[(ing_id(r['template']),1),(ing_id(r['addition']),1)],ing_id(r['base']),5,BOSS_LEVEL[m.group(1)],wstrikes(5,n)+1,'shield' if m.group(2)=='shield' else 'weapon')
    m=re.match(r'lne_paladins:(glacial|elder_guardian|wither|ender_dragon)_shield$',res)
    if m:
        r=first(res,'minecraft:smithing_transform')
        if r: emit(res,(OURS[m.group(1)],3),[(ing_id(r['template']),1),(ing_id(r['addition']),1)],ing_id(r['base']),5,BOSS_LEVEL[m.group(1)],10,'shield')
# ---- heavy armour
CHAINS=[('paladin',['paladins:paladin_armor','paladins:crusader_armor','paladins:netherite_crusader_armor',['armory_rpgs:justicar_armor','armory_rpgs:lightbringer_armor']]),
        ('warrior',['rogues:warrior_armor','rogues:berserker_armor','rogues:netherite_berserker_armor',['armory_rpgs:destroyer_armor','armory_rpgs:onslaught_armor']]),
        ('northling',['berserker_rpg:wildling','berserker_rpg:northling','berserker_rpg:netherite_northling',['berserker_rpg:warlord']]),
        ('war_archer',['archers_expansion:war_archer',None,'archers_expansion:netherite_war_archer',['archers_expansion:sentinel_archer']])]
PIECE_N={'head':5,'chest':8,'legs':7,'feet':4}
for name,(t2,t3,t4,t5s) in CHAINS:
    for piece,pn in PIECE_N.items():
        st=lambda tier: min(12,3+tier+(1 if pn>=7 else 0))
        r=first(f'{t2}_{piece}','minecraft:crafting_shaped')
        if r:
            metal,parts=split(crafting_counts(r))
            metal=metal or ('minecraft:iron_ingot',1)  # rivets and buckles for an armour of fur and leather
            emit(f'{t2}_{piece}',metal,parts,None,2,5,st(2),'armor')
        prev=f'{t2}_{piece}'
        if t3:
            r=first(f'{t3}_{piece}','minecraft:crafting_shaped')
            if r:
                metal,parts=split(crafting_counts(r))
                metal=metal or ('minecraft:iron_ingot',2)
                metal=(metal[0],max(1,math.ceil(metal[1]/2)))
                parts=[(k,max(1,math.ceil(v/2))) for k,v in parts]
                emit(f'{t3}_{piece}',metal,parts,prev,3,25,st(3),'armor')
            prev=f'{t3}_{piece}'
        r=first(f'{t4}_{piece}','minecraft:smithing_transform')
        if r:
            emit(f'{t4}_{piece}',('minecraft:netherite_ingot',1),[(ing_id(r['template']),1)],prev,4,45,st(4),'armor')
        prev=f'{t4}_{piece}'
        for i,t5 in enumerate(t5s):
            res=f'{t5}_{piece}'
            rs=[r for r in recipes.get(res,[]) if r['type']=='minecraft:smithing_transform']
            if not rs: continue
            r=rs[0]
            emit(res,('mod_template:draconite_ingot',max(1,math.ceil(pn/2))),[(ing_id(r['template']),1),(ing_id(r['addition']),1)],prev,5,80+5*i,st(5)+1,'armor')
os.makedirs(out,exist_ok=True)
for f in os.listdir(out):
    if f.endswith('.json'): os.remove(os.path.join(out,f))
for r in recs:
    ns,p=r['result'].split(':')
    with open(os.path.join(out,f'{ns}__{p}.json'),'w',encoding='utf-8') as fh:
        d={k:v for k,v in r.items() if v is not None}
        json.dump(d,fh,indent=2,ensure_ascii=False); fh.write('\n')
c=collections.Counter((r['kind'],r['tier']) for r in recs)
print(len(recs), sorted(c.items()))
missing=[x for x in registered if re.match(r'.*:(iron|golden|diamond|netherite|ruby|aeternium|aether|glacial|elder_guardian|wither|ender_dragon)_(claymore|great_hammer|mace|kite_shield|dagger|sickle|double_axe|glaive|berserker_axe|knuckle|rapier|spear|sword|axe|shield)$',x) and not x.startswith('minecraft:') and x not in {r['result'] for r in recs}]
print('not covered:',sorted(missing))
