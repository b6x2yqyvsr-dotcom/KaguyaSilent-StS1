// Dump geometry for every frame of several animations into one JSONL file.
// Usage: node dump_animation_frames.mjs <rig> <atlas> <out.jsonl> <fps> <anim1,anim2,...>
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const dist = path.resolve('lieren_render_spine/spine-core/package/dist');
const load = async (name) => import(pathToFileURL(path.join(dist, name + '.js')).href);
const { SkeletonBinary } = await load('SkeletonBinary');
const { TextureAtlas } = await load('TextureAtlas');
const { AtlasAttachmentLoader } = await load('AtlasAttachmentLoader');
const { Skeleton, Physics } = await load('Skeleton');
const { AnimationState } = await load('AnimationState');
const { AnimationStateData } = await load('AnimationStateData');

const [rigPath, atlasPath, outPath, fpsText, animList] = process.argv.slice(2);
const fps = parseFloat(fpsText);

const atlas = new TextureAtlas(fs.readFileSync(atlasPath, 'utf8'));
const data = new SkeletonBinary(new AtlasAttachmentLoader(atlas))
  .readSkeletonData(new Uint8Array(fs.readFileSync(rigPath)));

const skeleton = new Skeleton(data);
const state = new AnimationState(new AnimationStateData(data));

const out = fs.createWriteStream(outPath);
for (const name of animList.split(',')) {
  const clip = data.animations.find((a) => a.name === name);
  if (!clip) {
    console.error('missing animation', name);
    continue;
  }
  const count = Math.max(2, Math.ceil(clip.duration * fps - 1e-5) + 1);
  state.clearTracks();
  skeleton.setToSetupPose();
  state.setAnimation(0, name, false);
  let previousTime = 0;
  for (let i = 0; i < count; i++) {
    const time = Math.min(clip.duration, i / fps);
    state.update(time - previousTime);
    previousTime = time;
    state.apply(skeleton);
    skeleton.updateWorldTransform(Physics.none);
    const polygons = [];
    for (const slot of skeleton.drawOrder) {
      const attachment = slot.getAttachment();
      if (!attachment || !slot.bone.active) continue;
      const opacity = skeleton.color.a * slot.color.a * (attachment.color?.a ?? 1);
      if (opacity <= 0.001) continue;
      const kind = attachment.constructor.name;
      if (kind === 'RegionAttachment') {
        const world = new Float32Array(8);
        attachment.computeWorldVertices(slot, world, 0, 2);
        polygons.push({ name: slot.data.name, opacity, blend: slot.data.blendMode, v: Array.from(world),
          uv: attachment.uvs ? Array.from(attachment.uvs) : null, t: [0, 1, 2, 2, 3, 0] });
      } else if (kind === 'MeshAttachment') {
        const length = attachment.worldVerticesLength;
        const world = new Float32Array(length);
        attachment.computeWorldVertices(slot, 0, length, world, 0, 2);
        polygons.push({ name: slot.data.name, opacity, blend: slot.data.blendMode, v: Array.from(world),
          uv: attachment.uvs ? Array.from(attachment.uvs) : null,
          t: Array.from(attachment.triangles || []) });
      }
    }
    out.write(JSON.stringify({ anim: name, frame: i, time, count, polygons }) + '\n');
  }
  console.log(name, 'frames', count);
}
out.end();
