package com.hsp.common.testsupport.probe;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test classpath only: protected probe endpoints (login, permission, society context, audit columns). They are not
 * under {@code /api/v1/_test}, because that path is open without login.
 */
@RestController
@RequestMapping("/api/v1/_probe")
public class AuthProbeController {

    private final TestRecordRepository records;

    public AuthProbeController(TestRecordRepository records) {
        this.records = records;
    }

    @GetMapping("/whoami")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public Map<String, Object> whoami() {
        CurrentUser user = CurrentUser.require();
        return Map.of("personId", user.personId().toString(), "memberId", user.memberId().toString(),
                "societyId", user.societyId().toString(), "contextSociety", String.valueOf(SocietyContext.current()),
                "permissions", new TreeSet<>(user.permissions().stream().map(Enum::name).toList()));
    }

    @GetMapping("/people-view")
    @PreAuthorize("hasAuthority('PEOPLE_VIEW')")
    public String peopleView() {
        return "ok";
    }

    @PostMapping("/record")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> record() {
        TestRecord saved = records.save(new TestRecord("probe-" + System.nanoTime(), BigDecimal.ONE));
        return Map.of("createdBy", saved.getCreatedBy());
    }
}
