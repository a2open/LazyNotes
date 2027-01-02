import { registerHooks } from 'node:module';
import './arktsLoader.mjs';

// 保留实际选图、缩放和资源释放流程，只替换设备 API。
const kits = 'data:text/javascript,' + encodeURIComponent(`
  export const util = {}, fileIo = {}, image = { PropertyKey: { ORIENTATION: 'Orientation' } };
  export const photoAccessHelper = {
    PhotoSelectOptions: class {},
    PhotoViewMIMETypes: { IMAGE_TYPE: 'image' }
  };
`);
const hook = registerHooks({
  resolve(specifier, context, nextResolve) {
    if (['@kit.ArkTS', '@kit.CoreFileKit', '@kit.ImageKit', '@kit.MediaLibraryKit'].includes(specifier)) {
      return { url: kits, shortCircuit: true };
    }
    return nextResolve(specifier, context);
  }
});
const { util, fileIo: fs, image, photoAccessHelper } = await import(kits);
const { AvatarPicker } = await import('../entry/src/main/ets/ui/image/AvatarCache');
hook.deregister();

export const context = { getHostContext: () => ({ cacheDir: '/cache' }) };

export function fixture({ select, pack, orientation } = {}) {
  const events = [];
  let id = 0;
  let directory = false;
  util.generateRandomUUID = () => String(++id);
  photoAccessHelper.PhotoViewPicker = class {
    async select(options) {
      events.push([options.MIMEType, options.maxSelectNumber]);
      return select ? select() : { photoUris: ['photo://original'] };
    }
  };
  Object.assign(fs, {
    OpenMode: { READ_ONLY: 0, WRITE_ONLY: 1, CREATE: 2 },
    access: async () => directory,
    async mkdir(path) {
      if (directory) throw new Error('目录已存在');
      directory = true;
      events.push(['mkdir', path]);
    },
    open: async (path, mode) => ({ fd: mode === 0 ? 'input' : 'output' }),
    close: async file => events.push(file.fd),
    unlink: async path => events.push(['unlink', path])
  });
  image.createImageSource = () => ({
    getImageInfo: async () => ({ size: { width: 1600, height: 900 } }),
    async getImageProperty() {
      if (!orientation) throw new Error('无 EXIF');
      return orientation;
    },
    async createPixelMap({ desiredSize }) {
      events.push(desiredSize);
      return {
        rotate: async degree => events.push(['rotate', degree]),
        flip: async (x, y) => events.push(['flip', x, y]),
        release: async () => events.push('pixels')
      };
    },
    release: async () => events.push('source')
  });
  image.createImagePacker = () => ({
    async packToFile(pixels, fd, options) {
      events.push([fd, options.format, options.quality]);
      await pack?.();
    },
    release: async () => events.push('packer')
  });
  return { picker: new AvatarPicker(), events };
}
