import { readFileSync, writeFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import assert from 'node:assert/strict';

const git = (...args) => execFileSync('git', args, {encoding:'utf8'}).trim();
const props = readFileSync('version.properties','utf8');
const code = Number(/^versionCode=(\d+)$/m.exec(props)?.[1]);
const name = /^versionName=(\d+\.\d+\.\d+)$/m.exec(props)?.[1];
const stage = /^stage=(stage\d+)$/m.exec(props)?.[1];
assert(code > 0 && code <= 2100000000 && name && stage, 'Invalid Android version');
const log = readFileSync('CHANGELOG.md','utf8').replaceAll('\r','');
const section = log.split(/^## /m)[1];
assert.equal(section.split('\n')[0], name+'-'+stage);
const notes = section.slice(section.indexOf('\n')).trim();
assert(notes.length > 0);
const tag = 'v'+name;
const release = process.argv.includes('--release');
const tags = git('tag','--list','v*').split('\n').filter(t => /^v\d+\.\d+\.\d+(-stage\d+)?$/.test(t));
for(const old of tags) {
    const files = git('ls-tree','--name-only',old,'version.properties');
    const previous = files ? /^versionCode=(\d+)$/m.exec(git('show',old+':version.properties')) :
        /versionCode\s*=\s*(\d+)/.exec(git('show',old+':app/build.gradle.kts'));
    assert(previous, 'Missing versionCode in '+old);
    const same = old.replace(/-stage\d+$/,'') === tag;
    if (release && old===tag) throw Error('Tag already exists: '+tag);
    if (release && old.includes('-stage') && same) {
        assert.equal(Number(previous[1]),code);
        continue;
    }
    if (release) assert(code > Number(previous[1]), 'Increase versionCode beyond '+old);
    else if (git('merge-base',old,'HEAD')===git('rev-parse',old+'^{commit}'))
        assert(code > Number(previous[1]) || (same && code===Number(previous[1])), 'Version regression: '+old);
}
if (release) {
    assert.equal(process.env.RELEASE_TAG, tag, 'Confirm exact release tag');
    writeFileSync('release-notes.md',notes+'\n');
}
console.log('MedTrack '+tag+' ('+code+')');
