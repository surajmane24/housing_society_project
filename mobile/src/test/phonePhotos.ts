/**
 * Stand-ins for the camera, the gallery, the picture library and the cache folder of a phone. They follow the documentation and the native code of
 * expo-image-picker 58.0.10, expo-image-manipulator 58.0.16 and expo-file-system 58.0.18; the real ones are DC-14. Use:
 * `jest.mock('expo-image-picker', () => require('@/test/phonePhotos').picker)`, and the same with `manipulator` and `fileSystem`.
 */
interface OnDisk {
  size: number;
  width: number;
  height: number;
  /** What the file is: a photo as the camera made it (with its camera data), or a new JPEG made of pixels. */
  kind: 'original' | 'new JPEG';
}

const CACHE = 'file:///cache';
export const disk = new Map<string, OnDisk>();

export const phone = {
  permission: { granted: true, canAskAgain: true },
  /** What the camera or the gallery gives next; null = the person goes back. */
  next: null as null | { name: string; width: number; height: number; size: number },
  /** In this order: what was asked, opened and drawn. */
  calls: [] as string[],
  /** Bytes of a new JPEG. */
  jpegSize: (width: number, height: number, compress: number) => Math.round(width * height * compress * 0.25),
  /** The library cannot read the picture. */
  unreadable: false,
  /** Pictures and contexts that were not given back. */
  held: 0,
  pickerOptions: undefined as unknown,
};

export function resetPhone() {
  disk.clear();
  made = 0;
  Object.assign(phone, {
    permission: { granted: true, canAskAgain: true },
    next: { name: 'IMG.HEIC', width: 4000, height: 3000, size: 6_000_000 },
    calls: [],
    unreadable: false,
    held: 0,
    pickerOptions: undefined,
    jpegSize: (width: number, height: number, compress: number) => Math.round(width * height * compress * 0.25),
  });
}

let made = 0;
const originals = () => [...disk.keys()].filter((uri) => disk.get(uri)!.kind === 'original');
/** Photos as the camera made them that are still on the phone. */
export const originalsLeft = () => originals().length;

const launch = (what: string) => async (options: unknown) => {
  phone.calls.push(what);
  phone.pickerOptions = options;
  if (!phone.next) return { canceled: true, assets: null };
  const { name, ...picture } = phone.next;
  const uri = `${CACHE}/ImagePicker/${(made += 1)}-${name}`;
  disk.set(uri, { ...picture, kind: 'original' });
  return { canceled: false, assets: [{ uri, fileName: name, width: picture.width, height: picture.height }] };
};

export const picker = {
  requestCameraPermissionsAsync: async () => {
    phone.calls.push('ask camera');
    return phone.permission;
  },
  requestMediaLibraryPermissionsAsync: async () => {
    phone.calls.push('ask gallery');
    return { granted: true, canAskAgain: true };
  },
  launchCameraAsync: launch('camera'),
  launchImageLibraryAsync: launch('gallery'),
};

type Size = { width: number; height: number };
const held = () => {
  phone.held += 1;
  return { release: () => void (phone.held -= 1) };
};
const picture = ({ width, height }: Size) => ({
  width,
  height,
  ...held(),
  saveAsync: async (o: { format: string; compress: number; base64?: boolean }) => {
    phone.calls.push(`save ${o.format} ${o.compress} ${width}x${height}`);
    const uri = `${CACHE}/ImageManipulator/${(made += 1)}.jpg`;
    disk.set(uri, { width, height, size: phone.jpegSize(width, height, o.compress), kind: 'new JPEG' });
    return { uri, width, height, ...(o.base64 ? { base64: 'c21hbGw=' } : {}) };
  },
});

export const manipulator = {
  SaveFormat: { JPEG: 'jpeg', PNG: 'png', WEBP: 'webp' },
  ImageManipulator: {
    manipulate: (source: string | Size, limits: { maxWidth?: number; maxHeight?: number } = {}) => ({
      ...held(),
      renderAsync: async () => {
        const from = typeof source === 'string' ? disk.get(source) : source;
        if (phone.unreadable || !from) throw new Error('cannot be read');
        // `boundedSize` of the native code: smaller when it is above a limit, never larger
        const scale = Math.min(
          1,
          (limits.maxWidth ?? Infinity) / from.width,
          (limits.maxHeight ?? Infinity) / from.height,
        );
        return picture({ width: Math.round(from.width * scale), height: Math.round(from.height * scale) });
      },
    }),
  },
};

class File {
  constructor(readonly uri: string) {}
  get exists() {
    return disk.has(this.uri);
  }
  get size() {
    return disk.get(this.uri)?.size ?? 0;
  }
  delete() {
    if (!disk.delete(this.uri)) throw new Error('not there');
  }
  async bytes() {
    if (!disk.has(this.uri)) throw new Error('not there');
    return new TextEncoder().encode(disk.get(this.uri)!.kind);
  }
}
class Directory {
  uri: string;
  constructor(parent: string, name: string) {
    this.uri = `${parent}/${name}/`;
  }
  private files = () => [...disk.keys()].filter((uri) => uri.startsWith(this.uri));
  get exists() {
    return this.files().length > 0;
  }
  delete() {
    for (const uri of this.files()) disk.delete(uri);
  }
}
export const fileSystem = { File, Directory, Paths: { cache: CACHE } };
