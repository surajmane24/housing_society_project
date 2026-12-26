import * as ImagePicker from 'expo-image-picker';
import { rememberPhoto } from './photoCache';

export type PhotoSource = 'camera' | 'gallery';

/** The copy the phone gave, or that the camera is not allowed. Null: the person went back without a photo. */
export type PickedPhoto = { uri: string } | { refused: 'camera'; canAskAgain: boolean } | null;

/** One picture as it is: no editing step, and neither its bytes nor its camera data are asked for. */
const OPTIONS: ImagePicker.ImagePickerOptions = {
  mediaTypes: ['images'],
  allowsMultipleSelection: false,
  allowsEditing: false,
  base64: false,
  exif: false,
  quality: 1,
};

function picked(result: ImagePicker.ImagePickerResult): PickedPhoto {
  const uri = result.canceled ? undefined : result.assets[0]?.uri;
  if (!uri) return null;
  rememberPhoto(uri);
  return { uri };
}

/** Asks for the camera now and not before (AC-3.5), then opens it. The photo is not saved to the gallery. */
export async function takePhoto(): Promise<PickedPhoto> {
  const permission = await ImagePicker.requestCameraPermissionsAsync();
  if (!permission.granted) return { refused: 'camera', canAskAgain: permission.canAskAgain };
  return picked(await ImagePicker.launchCameraAsync(OPTIONS));
}

/** The photo chooser of the phone. It gives the app only the chosen picture, so no permission is asked for. */
export const choosePhoto = async (): Promise<PickedPhoto> => picked(await ImagePicker.launchImageLibraryAsync(OPTIONS));

export const pickPhoto = (source: PhotoSource): Promise<PickedPhoto> =>
  source === 'camera' ? takePhoto() : choosePhoto();
