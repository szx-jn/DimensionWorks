"""Extract the preview's actual 1.21.1 models and textures from local Minecraft.

Generated assets remain Mojang resources; they are not project MIT source.
Only reads the installed game archive; never changes the installation.
"""
import argparse
import hashlib
import json
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BLOCKS = ('grass_block', 'dirt_path', 'dirt', 'stone', 'oak_log', 'oak_leaves',
          'short_grass', 'poppy', 'dandelion', 'obsidian', 'crying_obsidian',
          'amethyst_block', 'snow_block')


def resource(identifier, category, suffix):
    namespace, name = identifier.split(':', 1) if ':' in identifier else ('minecraft', identifier)
    return f'assets/{namespace}/{category}/{name}{suffix}'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path, default=Path.home() / 'Library/Application Support/minecraft/libraries/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-extra.jar')
    args = parser.parse_args()
    output = ROOT / 'public/minecraft'
    provenance = []
    models = {}
    with zipfile.ZipFile(args.jar) as jar:
        def copy(member):
            data = jar.read(member)
            target = output / member
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            provenance.append({'resource': member, 'sha256': hashlib.sha256(data).hexdigest()})
            return data

        def model(identifier):
            member = resource(identifier, 'models', '.json')
            if member in models:
                return
            definition = json.loads(copy(member))
            models[member] = definition
            parent = definition.get('parent')
            if parent and not parent.startswith('builtin/'):
                model(parent)

        for name in BLOCKS:
            model(f'minecraft:block/{name}')
        textures = set()
        for definition in models.values():
            for value in definition.get('textures', {}).values():
                if not value.startswith('#'):
                    textures.add(resource(value, 'textures', '.png'))
            for element in definition.get('elements', []):
                for face in element['faces'].values():
                    value = face['texture']
                    if not value.startswith('#'):
                        textures.add(resource(value, 'textures', '.png'))
        for member in sorted(textures):
            copy(member)
            if member + '.mcmeta' in jar.namelist():
                copy(member + '.mcmeta')
        copy('assets/minecraft/textures/entity/player/wide/steve.png')
    (output / 'index.json').write_text(json.dumps({
        'blocks': {name: f'minecraft:block/{name}' for name in BLOCKS},
        'source': args.jar.name, 'minecraftVersion': '1.21.1',
        'rights': 'Minecraft resources © Mojang Studios. Local preview only; not MIT.',
        'resources': provenance,
    }, ensure_ascii=False, indent=2) + '\n')
    print(f'Extracted {len(provenance)} resources from {args.jar.name}')


if __name__ == '__main__':
    main()
