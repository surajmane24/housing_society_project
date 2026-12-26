import { disk, phone, resetPhone } from '@/test/phonePhotos';
import { choosePhoto, takePhoto } from './pickPhoto';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);

beforeEach(resetPhone);

describe('take or choose a photo (F-009 AC-3.5)', () => {
  it('asks for the camera when "Take a photo" is chosen, then opens it', async () => {
    expect(phone.calls).toEqual([]);
    expect(await takePhoto()).toEqual({ uri: [...disk.keys()][0] });
    expect(phone.calls).toEqual(['ask camera', 'camera']);
  });

  it.each([true, false])(
    'a refusal opens nothing and says whether the phone may ask again: %s',
    async (canAskAgain) => {
      phone.permission = { granted: false, canAskAgain };
      expect(await takePhoto()).toEqual({ refused: 'camera', canAskAgain });
      expect(phone.calls).toEqual(['ask camera']);
    },
  );

  it('the gallery is opened without any permission', async () => {
    expect(await choosePhoto()).toEqual({ uri: [...disk.keys()][0] });
    expect(phone.calls).toEqual(['gallery']);
  });

  it.each([takePhoto, choosePhoto])('one picture, no editing, no bytes and no camera data', async (open) => {
    await open();
    expect(phone.pickerOptions).toEqual({
      mediaTypes: ['images'],
      allowsMultipleSelection: false,
      allowsEditing: false,
      base64: false,
      exif: false,
      quality: 1,
    });
  });

  it('gives nothing when the person goes back', async () => {
    phone.next = null;
    expect(await takePhoto()).toBeNull();
    expect(await choosePhoto()).toBeNull();
  });
});
