package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-008 AC-13.2: every action of requirements 4a for all six roles (N1 to N16). A person without a flat: {@code NoticeVisibilityMatrixIT}. */
class NoticePermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    /** Residents read notices only with a current flat link. */
    @Override
    protected void prepare(LoggedIn in) {
        NoticeApiSupport.newLink(in, NoticeApiSupport.newFlat(in), "OWNER", null);
    }

    @Override
    protected List<Action> actions() {
        String api = "/api/v1/notices";
        String form = "\"title\":\"Lift closed\",\"category\":\"GENERAL\",\"text\":\"Until noon\",\"fileIds\":[]";
        return List.of(
                new Action("feed", Permission.NOTICES_VIEW, id -> get(api)),
                new Action("open", Permission.NOTICES_VIEW, id -> get(api + "/" + id)),
                new Action("all notices", Permission.NOTICES_MANAGE, id -> get("/api/v1/all-notices")),
                new Action("write", Permission.NOTICES_MANAGE, id -> json(post(api).header("Idempotency-Key", id.toString()), "{" + form + ",\"publish\":true,\"urgent\":false,\"pinned\":false}")),
                new Action("change", Permission.NOTICES_MANAGE, id -> json(put(api + "/" + id), "{\"version\":0," + form + "}")),
                new Action("publish", Permission.NOTICES_MANAGE, id -> json(post(api + "/" + id + "/publish"), "{\"version\":0,\"urgent\":false}")),
                new Action("delete a draft", Permission.NOTICES_MANAGE, id -> delete(api + "/" + id).param("version", "0")),
                new Action("pin", Permission.NOTICES_MANAGE, id -> json(post(api + "/" + id + "/pin"), "{\"version\":0}")),
                new Action("unpin", Permission.NOTICES_MANAGE, id -> json(post(api + "/" + id + "/unpin"), "{\"version\":0}")),
                new Action("withdraw", Permission.NOTICES_MANAGE, id -> json(post(api + "/" + id + "/withdraw"), "{\"version\":0,\"reason\":\"Wrong date\"}")),
                new Action("numbers before publishing", Permission.NOTICES_MANAGE, id -> get(api + "/audience")),
                new Action("read receipts, line", Permission.NOTICE_READS_VIEW, id -> get(api + "/" + id + "/reads/summary")),
                new Action("read receipts, list", Permission.NOTICE_READS_VIEW, id -> get(api + "/" + id + "/reads")),
                new Action("upload a file", Permission.NOTICES_MANAGE, id -> multipart("/api/v1/notice-files").file(new MockMultipartFile("file", "a.pdf", "application/pdf", TestPhotos.pdf("matrix")))),
                new Action("take back an upload", Permission.NOTICES_MANAGE, id -> delete("/api/v1/notice-files/" + id)),
                new Action("download a file", Permission.NOTICES_VIEW, id -> get(api + "/" + id + "/files/" + id)),
                new Action("take away a file", Permission.NOTICES_MANAGE, id -> delete(api + "/" + id + "/files/" + id).param("version", "0")));
    }

    /** A refused role leaves nothing behind, and nobody gets a message. */
    @Test
    void nothingIsWrittenByARefusedRole() throws Exception {
        LoggedIn in = login.active(Set.of(Role.TREASURER, Role.OWNER));
        prepare(in);
        for (Action a : actions()) {
            mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", in.bearer()));
        }
        for (String table : new String[] {"notice", "notice_read", "notification_request", "stored_file"}) {
            assertThat(OwnerJdbc.template().queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, in.society().getId())).as(table).isZero();
        }
    }

    /** No endpoint of notices without a line above. */
    @Test
    void everyNoticeEndpointIsInTheMatrix() {
        var found = mappings.getHandlerMethods().keySet().stream()
                .filter(i -> i.getPatternValues().stream().anyMatch(p -> p.startsWith("/api/v1/notice") || p.startsWith("/api/v1/all-notices"))).toList();
        assertThat(found).hasSize(actions().size());
    }
}
