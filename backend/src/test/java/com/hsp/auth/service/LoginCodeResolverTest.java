package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.service.LoginCodeResolver.Pending;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.Access;
import com.hsp.people.store.AccessDirectory.LoginAccess;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** F-025 design 5.4, AC-2.4, 3.10, 4.8, 7.1: who gets a code mail, and that a code without an address or a mail place can never be used. */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeResolverTest {

    private static final String HASH = "f".repeat(64);

    private final AccessDirectory directory = mock(AccessDirectory.class);
    private final LoginCodePlaces places = mock(LoginCodePlaces.class);
    private final LoginCodeStore store = mock(LoginCodeStore.class);
    private final HmacHasher hasher = mock(HmacHasher.class);
    private final HspAuthProperties props = mock(HspAuthProperties.class);
    private final LoginCodeResolver resolver = new LoginCodeResolver(directory, places, store, hasher, props, Clock.systemUTC());
    private final UUID society = UUID.randomUUID();
    private final Pending pending = new Pending(UUID.randomUUID(), MobileNumber.of("9876543210"), "482913", true);

    @BeforeEach
    void setUp() {
        when(props.codeTtl()).thenReturn(Duration.ofMinutes(10));
        when(hasher.hash("email:asha.p@example.in")).thenReturn(HASH);
    }

    private void person(String email) {
        person(email, true);
    }

    private void person(String email, boolean confirmed) {
        Access access = new Access(UUID.randomUUID(), UUID.randomUUID(), society, Set.of(Role.OWNER), MemberStatus.INVITED);
        when(directory.findForLogin(eq(pending.mobile()), any())).thenReturn(Optional.of(new LoginAccess(access, "Asha Patil", "mr", email, confirmed, "Green Park")));
    }

    @Test
    void aPersonWithAnAddressGetsHisMailAfterThePlacesAndTheArming(CapturedOutput output) {
        person("Asha.P@Example.in");
        when(places.take(HASH, society, true)).thenReturn(LoginCodePlaces.Result.TAKEN);
        when(store.arm(pending.codeRequestId(), HASH)).thenReturn(true);
        assertThat(resolver.resolve(pending)).contains(new LoginCodeMail("Asha.P@Example.in", "Asha Patil", "Green Park", society, "mr", "482913",
                Duration.ofMinutes(10)));
        InOrder order = inOrder(places, store);
        order.verify(places).take(HASH, society, true);
        order.verify(store).arm(pending.codeRequestId(), HASH);
        assertThat(output.getAll()).doesNotContain("482913").doesNotContainIgnoringCase("asha");
    }

    /** B-097: an address nobody confirmed can be a typing mistake; the mail to it has no name. */
    @Test
    void theNameIsOnlyInTheMailToAConfirmedAddress() {
        person("asha.p@example.in", false);
        when(places.take(HASH, society, true)).thenReturn(LoginCodePlaces.Result.TAKEN);
        when(store.arm(pending.codeRequestId(), HASH)).thenReturn(true);
        assertThat(resolver.resolve(pending)).contains(new LoginCodeMail("asha.p@example.in", null, "Green Park", society, "mr", "482913", Duration.ofMinutes(10)));
    }

    @Test
    void anUnknownNumberGetsNothingAndLeavesNoLine(CapturedOutput output) {
        when(directory.findForLogin(any(), any())).thenReturn(Optional.empty());
        assertThat(resolver.resolve(pending)).isEmpty();
        verifyNoInteractions(places, store);
        assertThat(output.getAll()).doesNotContain("login code");
    }

    /** AC-7.1, E-14: no address, or an old one that breaks the format rule. The same as an unknown number: no place, no mail, no line. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "asha", "asha@example.in\r\nBcc: x@evil.example", "Asha <asha@example.in>"})
    void aPersonWithoutAUsableAddressIsLikeAnUnknownNumber(String email, CapturedOutput output) {
        person(email);
        assertThat(resolver.resolve(pending)).isEmpty();
        verifyNoInteractions(places, store);
        assertThat(output.getAll()).doesNotContain("login code");
    }

    /** AC-2.4, 4.1 (f): no place, no arming, no mail, and no line from here. */
    @ParameterizedTest
    @EnumSource(value = LoginCodePlaces.Result.class, names = "TAKEN", mode = EnumSource.Mode.EXCLUDE)
    void aCodeWithoutAMailPlaceIsNeverArmed(LoginCodePlaces.Result refused, CapturedOutput output) {
        person("asha.p@example.in");
        when(places.take(HASH, society, true)).thenReturn(refused);
        assertThat(resolver.resolve(pending)).isEmpty();
        verify(store, never()).arm(any(), any());
        assertThat(output.getAll()).doesNotContain("login code");
    }

    @Test
    void anErrorOfThePlacesArmsNothingAndItsTextIsNotLogged(CapturedOutput output) {
        person("asha.p@example.in");
        when(places.take(any(), any(), anyBoolean())).thenThrow(new IllegalStateException("no connection for asha.p@example.in 482913"));
        assertThat(resolver.resolve(pending)).isEmpty();
        verify(store, never()).arm(any(), any());
        assertThat(output.getAll().lines().filter(l -> l.matches(".* WARN .*hsp\\.auth\\..*"))).singleElement().asString()
                .endsWith("A login code could not be prepared (IllegalStateException)");
        assertThat(output.getAll()).doesNotContain("482913").doesNotContain("asha.p");
    }

    /** The code was used or cancelled in between (a change of the address, slice D): nothing is mailed. */
    @Test
    void aCancelledCodeIsNotMailed() {
        person("asha.p@example.in");
        when(places.take(HASH, society, true)).thenReturn(LoginCodePlaces.Result.TAKEN);
        when(store.arm(any(), any())).thenReturn(false);
        assertThat(resolver.resolve(pending)).isEmpty();
    }

    @Test
    void theCarriersShowNothing() {
        assertThat(pending.toString()).isEqualTo("Pending[hidden]");
        assertThat(new LoginCodeMail("asha.p@example.in", "Asha", "Green Park", society, "en", "482913", Duration.ofMinutes(10)).toString())
                .isEqualTo("LoginCodeMail[hidden]");
    }
}
