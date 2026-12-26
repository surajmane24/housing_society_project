import { createHspClient, uploadComplaintPhoto, type PhoneFile } from '@hsp/shared/api';
import { normalizeBodyInitAsync } from 'expo/src/winter/fetch/RequestUtils';

/**
 * The body of an upload as the phone writes it, with the `FormData` and the `Request` of React Native and the installed `fetch` of Expo instead of those
 * of Node: SDK 58 refuses the `{ uri, name, type }` object that React Native knew before. If an update of Expo changes that, this test says so.
 */
const RnFormData = jest.requireActual('react-native/Libraries/Network/FormData').default;
const rnFetch = jest.requireActual('whatwg-fetch');
const node = { FormData, Request, Headers };

beforeAll(() => {
  jest.requireActual('expo/src/winter/FormData').installFormDataPatch(RnFormData);
  Object.assign(globalThis, { FormData: RnFormData, Request: rnFetch.Request, Headers: rnFetch.Headers });
});
afterAll(() => void Object.assign(globalThis, node));

/** What Expo's `fetch` sends for a request. */
async function written(body: unknown) {
  const { body: bytes, overriddenHeaders } = await normalizeBodyInitAsync(body as never);
  return { text: new TextDecoder().decode(bytes!), type: overriddenHeaders?.[0]?.[1] };
}

const PART =
  /^--\S+\r\ncontent-disposition: form-data; name="file"; filename="photo\.jpg"\r\ncontent-type: image\/jpeg\r\n\r\nPIXELS\r\n--\S+--\r\n$/;

describe('the photo in the body of an upload on the phone (F-009 AC-3.6, AC-3.8)', () => {
  it('is a file part named photo.jpg with its bytes, also when it is sent again after the login was renewed', async () => {
    const sent: { text: string; type: string | undefined }[] = [];
    const session = { getAccessToken: () => 'token', renew: async () => true };
    const fetch = async (request: Request) => {
      sent.push(await written((request as unknown as { _bodyInit: unknown })._bodyInit));
      return sent.length === 1
        ? new Response('{}', { status: 401 })
        : new Response('{"id":"1","kind":"JPEG"}', { status: 201, headers: { 'content-type': 'application/json' } });
    };
    const client = createHspClient({ baseUrl: 'http://api.test', session, fetch: fetch as typeof globalThis.fetch });
    const bytes: PhoneFile['bytes'] = async () => new TextEncoder().encode('PIXELS');
    expect(await uploadComplaintPhoto(client, { name: 'photo.jpg', type: 'image/jpeg', bytes })).toMatchObject({
      id: '1',
    });
    expect(sent).toHaveLength(2);
    for (const { text, type } of sent) {
      expect(text).toMatch(PART);
      expect(type).toMatch(/^multipart\/form-data; boundary=/);
    }
  });

  it('would not be sent as the address of a file', async () => {
    const form = new FormData();
    form.append('file', { uri: 'file:///cache/a.jpg', name: 'a.jpg', type: 'image/jpeg' } as never);
    await expect(written(form)).rejects.toThrow('Unsupported FormDataPart implementation');
  });
});
