"""Build GRAV's reviewed bodyweight library: assets/daily/moves.json + tinted-mask WebP frames.
Frames: Flow exercise dataset SVGs (CC0-1.0). Text: Flow/Hasan Emir Yildirim (MIT), free-exercise-db (MIT) cues,
or written by GRAV where the source text did not match the frames."""
import json, subprocess, sys, os, pathlib
from PIL import Image
SRC = pathlib.Path(sys.argv[1]); OUT = pathlib.Path(sys.argv[2])
flow = {e['id']: e for e in json.load(open(SRC / 'flow/repo/data/exercises.json'))}
FLOW_TXT = 'Flow exercise dataset / Hasan Emir Yıldırım exercises-dataset (MIT)'
FREE_TXT = 'free-exercise-db-with-videos (MIT)'
GRAV_TXT = 'Written by GRAV (source text did not match the movement shown)'

# kind: warmup | main | cooldown; impact: low | high; equip: none | chair | wall
M = [
 # id, flowId, name, kind, pattern, impact, equip, level(1-3), mode, amount, steps, cues, textSource
 ('march', None, 'March in place', 'warmup', 'cardio', 'low', 'none', 1, 'time', 45,
  ['Stand tall with your arms relaxed.', 'Lift one knee to hip height, then the other, at an easy rhythm.', 'Swing your arms naturally and breathe steadily.'],
  ['Stay tall', 'Land softly'], GRAV_TXT),
 ('arm_circles', None, 'Arm circles', 'warmup', 'mobility', 'low', 'none', 1, 'time', 30,
  ['Stand with feet hip-width apart and arms out to the sides.', 'Draw small circles forward, slowly making them bigger.', 'Halfway through, reverse the direction.'],
  ['Relax your neck', 'Keep circles smooth'], GRAV_TXT),
 ('squat_reach', '1685', 'Squat to overhead reach', 'warmup', 'squat', 'low', 'none', 1, 'reps', 10,
  ['Stand with feet shoulder-width apart, toes slightly out.', 'Push your hips back and bend your knees into a comfortable squat.', 'Stand up and reach both arms overhead.', 'Lower your arms and repeat.'],
  ['Heels stay down', 'Knees follow toes'], FLOW_TXT),
 ('hip_circles', '0257', 'Hip circles on all fours', 'warmup', 'mobility', 'low', 'none', 1, 'time', 40,
  ['Start on hands and knees, hands under shoulders, knees under hips.', 'Lift one knee slightly and draw slow circles with it from the hip.', 'Switch direction, then switch sides halfway through.'],
  ['Move leg from the hip', 'Keep upper body stable', 'Smooth, controlled circles'], GRAV_TXT + '; cues: ' + FREE_TXT),
 ('high_knee_wall', '3636', 'Wall knee drives', 'warmup', 'cardio', 'low', 'wall', 1, 'time', 40,
  ['Stand facing a wall with your hands on it at chest height.', 'Drive one knee up toward your chest, then lower it.', 'Alternate legs at a steady pace, staying light on your feet.'],
  ['Keep your chest up', 'Brace your core'], FLOW_TXT),

 ('wall_pushup', '0659', 'Wall push-up', 'main', 'push', 'low', 'wall', 1, 'reps', 10,
  ['Stand facing a wall, a little more than arm\'s length away.', 'Place your hands on the wall at shoulder height, slightly wider than your shoulders.', 'Bend your elbows to bring your chest toward the wall, body in one straight line.', 'Press back to straight arms.'],
  ['Body in one line', 'Lower under control'], FLOW_TXT),
 ('incline_pushup', '0493', 'Incline push-up', 'main', 'push', 'low', 'chair', 2, 'reps', 8,
  ['Place your hands on a sturdy chair seat or step, slightly wider than your shoulders.', 'Walk your feet back so your body forms a straight line from head to heels.', 'Lower your chest toward the edge by bending your elbows.', 'Push back up to straight arms.'],
  ['Maintain a straight line', 'Core engaged', 'Exhale as you push up'], FLOW_TXT + '; cues: ' + FREE_TXT),
 ('knee_pushup', '3211', 'Kneeling push-up', 'main', 'push', 'low', 'none', 2, 'reps', 8,
  ['Kneel and place your hands on the floor slightly wider than your shoulders.', 'Walk your hands forward until your body is in a line from head to knees.', 'Bend your elbows to lower your chest toward the floor.', 'Press back up, keeping your hips in line.'],
  ['Hips stay in line', 'Elbows angled back'], GRAV_TXT),
 ('pushup', '0662', 'Push-up', 'main', 'push', 'low', 'none', 3, 'reps', 8,
  ['Start in a high plank, hands slightly wider than your shoulders.', 'Lower your body as one unit until your chest is just above the floor.', 'Push back up to the start.'],
  ['Body in one line', 'Lower under control'], FLOW_TXT),
 ('glute_bridge', '3013', 'Glute bridge', 'main', 'hinge', 'low', 'none', 1, 'reps', 12,
  ['Lie on your back, knees bent, feet flat, arms by your sides.', 'Squeeze your glutes and lift your hips until knees, hips and shoulders line up.', 'Pause at the top, then lower slowly.'],
  ['Push through your heels', 'Don\'t arch your lower back'], FLOW_TXT),
 ('bridge_march', '3561', 'Glute bridge march', 'main', 'hinge', 'low', 'none', 2, 'reps', 10,
  ['Lift into a glute bridge.', 'Keeping your hips level, lift one foot and bring the knee toward your chest.', 'Put it down and switch legs. Each lift is one rep.'],
  ['Hips stay level', 'Slow and controlled'], FLOW_TXT),
 ('split_squat', '2368', 'Split squat', 'main', 'lunge', 'low', 'none', 2, 'reps', 8,
  ['Stand in a long stride, one foot about two feet in front of the other.', 'Bend both knees to lower straight down until your back knee hovers above the floor.', 'Push through your front heel to rise. Do all reps, then switch legs.'],
  ['Torso upright', 'Front knee over ankle'], FLOW_TXT),
 ('forward_lunge', '3470', 'Forward lunge', 'main', 'lunge', 'low', 'none', 3, 'reps', 10,
  ['Stand with feet hip-width apart, hands on hips.', 'Step forward and lower until both knees bend to about 90 degrees.', 'Push off the front foot to return. Alternate legs.'],
  ['Front knee over ankle', 'Step back with control'], FLOW_TXT),
 ('calf_raise', '1373', 'Calf raise', 'main', 'legs', 'low', 'chair', 1, 'reps', 15,
  ['Stand tall with one hand on a chair back or wall for balance.', 'Rise onto the balls of your feet.', 'Pause, then lower your heels slowly.'],
  ['Rise straight up', 'Lower slowly'], FLOW_TXT),
 ('dead_bug', '0276', 'Dead bug', 'main', 'core', 'low', 'none', 2, 'reps', 10,
  ['Lie on your back, arms pointing to the ceiling, hips and knees bent to 90 degrees.', 'Press your lower back gently into the floor.', 'Slowly extend one arm overhead and the opposite leg out, just above the floor.', 'Return and switch sides. Each side is one rep.'],
  ['Lower back stays down', 'Move slowly'], FLOW_TXT),
 ('plank_tap', '3239', 'Kneeling plank shoulder tap', 'main', 'core', 'low', 'none', 2, 'reps', 12,
  ['Start on your knees with hands under your shoulders, body in a line from head to knees.', 'Lift one hand to tap the opposite shoulder.', 'Place it back down and switch. Keep your hips still.'],
  ['Hips stay still', 'Brace your core'], GRAV_TXT),
 ('side_plank', '0705', 'Side plank hip lift', 'main', 'core', 'low', 'none', 3, 'time', 30,
  ['Lie on your side, forearm under your shoulder, legs stacked.', 'Lift your hips so your body forms a straight line.', 'Lower your hips a little and lift again with control. Switch sides halfway.'],
  ['Elbow under shoulder', 'Don\'t let hips sag'], FLOW_TXT + '; cues: ' + FREE_TXT),
 ('mountain_climber', '0630', 'Mountain climber', 'main', 'cardio', 'high', 'none', 3, 'time', 30,
  ['Start in a high plank, hands under your shoulders.', 'Drive one knee toward your chest, then switch legs.', 'Keep alternating at a steady pace with your hips low.'],
  ['Hips low', 'Breathe evenly'], FLOW_TXT),
 ('squat', None, 'Bodyweight squat', 'main', 'squat', 'low', 'none', 1, 'reps', 12,
  ['Stand with feet shoulder-width apart.', 'Push your hips back and bend your knees as if sitting into a chair.', 'Go as low as is comfortable with heels down, then stand up.'],
  ['Heels stay down', 'Knees follow toes', 'Chest up'], GRAV_TXT),
 ('bird_dog', None, 'Bird dog', 'main', 'core', 'low', 'none', 1, 'reps', 10,
  ['Start on hands and knees.', 'Reach one arm forward and the opposite leg back until both are level with your body.', 'Pause, return, and switch sides. Each side is one rep.'],
  ['Keep your back flat', 'Move slowly'], GRAV_TXT),

 ('hamstring_stretch', '1511', 'Standing hamstring stretch', 'cooldown', 'stretch', 'low', 'none', 1, 'time', 40,
  ['Step one foot forward, heel down and toes up.', 'With a straight back, hinge forward at the hips until you feel the back of the leg stretch.', 'Hold, breathing slowly. Switch legs halfway.'],
  ['Hinge from hips', 'Avoid locking knees', 'Don\'t bounce'], FLOW_TXT + '; cues: ' + FREE_TXT),
 ('runners_stretch', '1585', 'Runner\'s lunge stretch', 'cooldown', 'stretch', 'low', 'none', 1, 'time', 40,
  ['Step one foot forward into a lunge, back leg long.', 'Sink your hips gently until you feel a stretch at the front of the back hip.', 'Hold, then switch sides halfway.'],
  ['Keep back leg long', 'Lift chest'], FLOW_TXT + '; cues: ' + FREE_TXT),
 ('chest_stretch', '1271', 'Doorway chest stretch', 'cooldown', 'stretch', 'low', 'wall', 1, 'time', 30,
  ['Stand beside a door frame or wall.', 'Place your forearm and palm on it at shoulder height.', 'Turn your body gently away until you feel a stretch across the chest. Switch sides halfway.'],
  ['Shoulders relaxed', 'Gentle stretch only'], GRAV_TXT),
 ('back_stretch', '0690', 'Seated lower back stretch', 'cooldown', 'stretch', 'low', 'chair', 1, 'time', 30,
  ['Sit near the front of a chair with feet flat.', 'Fold forward slowly, letting your chest rest toward your thighs.', 'Relax your head and breathe. Roll up slowly to finish.'],
  ['Relax neck and head', 'Breathe and relax deeper'], FLOW_TXT + '; cues: ' + FREE_TXT),
 ('calf_stretch', '1398', 'Wall calf stretch', 'cooldown', 'stretch', 'low', 'wall', 1, 'time', 30,
  ['Face a wall with hands on it at shoulder height.', 'Step one foot back, heel flat, back leg straight.', 'Lean in until you feel the calf stretch. Switch legs halfway.'],
  ['Back heel down', 'Gentle lean'], FLOW_TXT),
]

img_dir = OUT / 'moves'; img_dir.mkdir(parents=True, exist_ok=True)
lib = []
for (mid, fid, name, kind, pattern, impact, equip, level, mode, amount, steps, cues, txt) in M:
    rec = dict(id=mid, name=name, kind=kind, pattern=pattern, lowImpact=impact == 'low', equipment=equip,
               level=level, mode=mode, amount=amount, steps=steps, cues=cues, textCredit=txt, frames=[], sequence=[],
               frameMs=0, mediaCredit=None)
    if fid:
        e = flow[fid]; anim = e['animation']
        for k, f in enumerate(anim['frames']):
            png = img_dir / f'{mid}_{k}.png'
            subprocess.run(['rsvg-convert', '-w', '320', '-h', '320', '-a', '-o', str(png), str(SRC / 'flow/repo' / f)], check=True)
            im = Image.open(png).convert('RGBA')
            # Mask: keep alpha, paint white; the app tints it with the theme ink.
            a = im.getchannel('A')
            mask = Image.new('RGBA', im.size, (255, 255, 255, 0)); mask.putalpha(a)
            webp = img_dir / f'{mid}_{k}.webp'
            mask.save(webp, 'WEBP', lossless=True, quality=100); png.unlink()
            rec['frames'].append(f'daily/moves/{mid}_{k}.webp')
        rec['sequence'] = anim['sequence']; rec['frameMs'] = max(anim['frameDurationMs'] * 3, 450)
        rec['mediaCredit'] = f'Illustration: Flow exercise dataset #{fid} (CC0-1.0, github.com/ozansozuozgit/flow-exercise-dataset)'
    lib.append(rec)
json.dump({'version': 1, 'exercises': lib}, open(OUT / 'moves.json', 'w'), ensure_ascii=False, indent=1)
print(len(lib), 'moves;', sum(1 for r in lib if r['frames']), 'with frames')
