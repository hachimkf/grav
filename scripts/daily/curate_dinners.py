"""Curated Forkue dinner subset for GRAV (CC-BY-4.0). Keeps recipe URL + attribution; bundles only
images whose own licence is CC-BY-4.0 (Forkue's), with their credit. Missing calories stay null."""
import json, sys, hashlib, pathlib, urllib.request, time, collections
src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
data = json.load(open(src))
din = [r for r in data['recipes'] if r.get('course') == 'Dinner']
def h(r): return hashlib.sha1(r['id'].encode()).hexdigest()
def cal(r): return (r.get('nutrition') or {}).get('calories')
def ok(r): return r['minutes'].get('total') and r['minutes']['total'] <= 75 and r.get('servings') and r.get('ingredients')
pool = sorted([r for r in din if ok(r)], key=h)
quota = {'u400': 60, '400-600': 80, '600-800': 55, 'over': 6, 'none': 4}
def band(r):
    c = cal(r)
    if c is None: return 'none'
    return 'u400' if c < 400 else '400-600' if c <= 600 else '600-800' if c <= 800 else 'over'
picked, count = [], collections.Counter()
# First guarantee dietary coverage, then fill quotas.
quick = sorted(pool, key=lambda r: (r['minutes']['total'] > 30, r['minutes']['total'] > 45, h(r)))
for need, n in [('vegan', 30), ('vegetarian', 45), ('pescatarian', 20), ('gluten-free', 30), ('dairy-free', 25)]:
    for r in quick:
        if sum(need in x.get('diet', []) for x in picked) >= n: break
        if r in picked or need not in r.get('diet', []) or count[band(r)] >= quota[band(r)]: continue
        picked.append(r); count[band(r)] += 1
for r in pool:
    if r in picked or count[band(r)] >= quota[band(r)]: continue
    picked.append(r); count[band(r)] += 1
img_dir = out / 'dinner'; img_dir.mkdir(parents=True, exist_ok=True)
rows = []
for r in picked:
    img = r.get('image')
    image = None
    if img and img.get('license') == 'CC-BY-4.0':
        f = img_dir / f"{r['id']}.webp"
        if not f.exists():
            try:
                req = urllib.request.Request(img['thumb'], headers={'User-Agent': 'GRAV-curation/1.0'})
                f.write_bytes(urllib.request.urlopen(req, timeout=30).read()); time.sleep(0.2)
            except Exception as e:
                print('image skipped', r['id'], type(e).__name__)
        if f.exists(): image = {'file': f'daily/dinner/{f.name}', 'credit': img['credit'], 'license': img['license'], 'creditUrl': img.get('creditUrl')}
    n = r.get('nutrition') or {}
    rows.append({
        'id': r['id'], 'name': r['name'], 'url': r['url'], 'description': r.get('description', ''),
        'cuisine': r.get('cuisine', ''), 'prep': r['minutes'].get('prep'), 'cook': r['minutes'].get('cook'),
        'total': r['minutes']['total'], 'servings': r['servings'], 'difficulty': r.get('difficulty'),
        'diet': r.get('diet', []), 'tags': r.get('tags', []), 'ingredients': r['ingredients'],
        'calories': n.get('calories'), 'protein': n.get('protein_g'), 'carbs': n.get('carbs_g'), 'fat': n.get('fat_g'),
        'attribution': r['attribution'], 'license': r['license'], 'image': image,
    })
json.dump({'source': data['source'], 'site': data['site'], 'license': data['license'], 'licenseUrl': data['licenseUrl'],
           'built': data['built'], 'recipes': rows}, open(out / 'dinners.json', 'w'), ensure_ascii=False, indent=0)
print(len(rows), 'recipes', dict(count), 'images', sum(1 for x in rows if x['image']))
print(collections.Counter(d for x in rows for d in x['diet']).most_common())
