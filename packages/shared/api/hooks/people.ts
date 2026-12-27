import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { updateMe, type UpdateMeInput } from '../people';
import {
  changePersonMobile,
  fetchEmailSummary,
  fetchPerson,
  invitePerson,
  listPeople,
  personAction,
  updatePerson,
  type InviteInput,
  type PeopleFilters,
  type PersonAction,
  type UpdatePersonInput,
} from '../people';
import { changePersonEmail } from '../loginEmail';
import type { HspClient } from '../client';
import { meQueryKey } from './auth';

export const peopleQueryKey = ['people'] as const;
export const personQueryKey = (id: string) => ['people', 'person', id] as const;

/** The people list (S-5). The page before stays on screen while the next one loads. */
export function usePeople(client: HspClient, filters: PeopleFilters, enabled = true) {
  return useQuery({
    queryKey: [...peopleQueryKey, 'list', filters],
    queryFn: () => listPeople(client, filters),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function usePerson(client: HspClient, id: string, enabled = true) {
  return useQuery({ queryKey: personQueryKey(id), queryFn: () => fetchPerson(client, id), enabled });
}

/** The number above the people list (F-025 AC-7.5); ask only with `PEOPLE_LOGIN_EMAIL`. */
export function useEmailSummary(client: HspClient, enabled: boolean) {
  return useQuery({
    queryKey: [...peopleQueryKey, 'email-summary'],
    queryFn: () => fetchEmailSummary(client),
    enabled,
  });
}

/** Every change makes the lists stale; the one person is replaced by the answer. */
function useAfterChange() {
  const queryClient = useQueryClient();
  return (id?: string, answer?: unknown) => {
    if (id && answer) queryClient.setQueryData(personQueryKey(id), answer);
    void queryClient.invalidateQueries({ queryKey: [...peopleQueryKey, 'list'] });
    void queryClient.invalidateQueries({ queryKey: [...peopleQueryKey, 'email-summary'] });
  };
}

export function useInvite(client: HspClient) {
  const after = useAfterChange();
  return useMutation({
    mutationFn: (input: InviteInput) => invitePerson(client, input),
    onSuccess: (person) => after(person.id, person),
  });
}

export function useUpdatePerson(client: HspClient, id: string) {
  const after = useAfterChange();
  return useMutation({
    mutationFn: (input: UpdatePersonInput) => updatePerson(client, id, input),
    onSuccess: (person) => after(id, person),
  });
}

export function useChangeMobile(client: HspClient, id: string) {
  const after = useAfterChange();
  return useMutation({
    mutationFn: (input: { mobile: string; version: number }) => changePersonMobile(client, id, input),
    onSuccess: (person) => after(id, person),
  });
}

/** Another login address for somebody else (S-7, F-025 US-9); only with `PEOPLE_LOGIN_EMAIL`. */
export function useChangePersonEmail(client: HspClient, id: string) {
  const after = useAfterChange();
  return useMutation({
    mutationFn: (input: { email: string; version: number; confirmed: true }) => changePersonEmail(client, id, input),
    onSuccess: (person) => after(id, person),
  });
}

/** Deactivate, reactivate, renew or cancel an invite. After a cancel the person is gone, so its cache entry is dropped. */
export function usePersonAction(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  const after = useAfterChange();
  return useMutation({
    mutationFn: (input: { action: PersonAction; version: number }) =>
      personAction(client, id, input.action, input.version),
    onSuccess: (person, input) => {
      if (input.action === 'cancel') queryClient.removeQueries({ queryKey: personQueryKey(id) });
      after(person ? id : undefined, person);
    },
  });
}

/** Edit my own profile (S-8). The answer replaces the cached profile. */
export function useUpdateMe(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: UpdateMeInput) => updateMe(client, input),
    onSuccess: (me) => queryClient.setQueryData(meQueryKey, me),
  });
}
