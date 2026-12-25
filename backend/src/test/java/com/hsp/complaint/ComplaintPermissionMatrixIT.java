package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-009 design 7.1, 7.2: every address of complaints for all six roles, each with a current flat. Without a flat: {@code ComplaintVisibilityIT}. */
class ComplaintPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    /** Residents have complaints only with a current flat link. */
    @Override
    protected void prepare(LoggedIn in) {
        ResidentApiSupport.newLink(in, ResidentApiSupport.newFlat(in), "OWNER", null);
    }

    @Override
    protected List<Action> actions() {
        String mine = ComplaintApiSupport.MINE;
        String all = ComplaintApiSupport.ALL;
        Set<Permission> either = Set.of(Permission.COMPLAINTS_OWN, Permission.COMPLAINTS_MANAGE);
        return List.of(
                new Action("my complaints", Permission.COMPLAINTS_OWN, id -> get(mine)),
                new Action("raise", Permission.COMPLAINTS_OWN, id -> json(post(mine).header("Idempotency-Key", id.toString()),
                        "{\"category\":\"LIFT\",\"about\":\"COMMON_AREA\",\"title\":\"Lift stops\",\"description\":\"It stops between two floors.\"}")),
                new Action("open mine", Permission.COMPLAINTS_OWN, id -> get(mine + "/" + id)),
                new Action("comment", Permission.COMPLAINTS_OWN, id -> step(post(mine + "/" + id + "/comments"), "{\"text\":\"Hello?\"}")),
                new Action("confirm", Permission.COMPLAINTS_OWN, id -> step(post(mine + "/" + id + "/confirm"), "{\"statusVersion\":0}")),
                new Action("not solved", Permission.COMPLAINTS_OWN, id -> step(post(mine + "/" + id + "/not-solved"), "{\"statusVersion\":0,\"reason\":\"Still stops\"}")),
                new Action("withdraw", Permission.COMPLAINTS_OWN, id -> step(post(mine + "/" + id + "/withdraw"), "{\"statusVersion\":0}")),
                new Action("rate", Permission.COMPLAINTS_OWN, id -> step(post(mine + "/" + id + "/rating"), "{\"stars\":4}")),
                new Action("all complaints", Permission.COMPLAINTS_MANAGE, id -> get(all)),
                new Action("open one", Permission.COMPLAINTS_MANAGE, id -> get(all + "/" + id)),
                new Action("who can be assigned", Permission.COMPLAINTS_MANAGE, id -> get(all + "/handlers")),
                new Action("assign", Permission.COMPLAINTS_MANAGE, id -> step(put(all + "/" + id + "/assignee"), "{\"stateVersion\":0}")),
                new Action("work given to", Permission.COMPLAINTS_MANAGE, id -> step(put(all + "/" + id + "/work-given-to"), "{\"stateVersion\":0,\"text\":\"Vikas\"}")),
                new Action("start", Permission.COMPLAINTS_MANAGE, id -> step(post(all + "/" + id + "/start"), "{\"stateVersion\":0}")),
                new Action("resolve", Permission.COMPLAINTS_MANAGE, id -> step(post(all + "/" + id + "/resolve"), "{\"stateVersion\":0,\"note\":\"Repaired\"}")),
                new Action("reopen", Permission.COMPLAINTS_MANAGE, id -> step(post(all + "/" + id + "/reopen"), "{\"stateVersion\":0,\"reason\":\"Wrong lift\"}")),
                new Action("category", Permission.COMPLAINTS_MANAGE, id -> step(put(all + "/" + id + "/category"), "{\"stateVersion\":0,\"category\":\"OTHER\"}")),
                new Action("note or reply", Permission.COMPLAINTS_MANAGE, id -> step(post(all + "/" + id + "/entries"), "{\"text\":\"Ask the plumber\"}")),
                new Action("figures", Permission.COMPLAINTS_MANAGE, id -> get(all + "/figures")),
                new Action("take a text away", Permission.COMPLAINTS_MANAGE, id -> step(post(all + "/" + id + "/removals"), "{\"target\":\"TITLE\",\"reason\":\"It names a neighbour\"}")),
                new Action("upload a photo", either, id -> multipart(ComplaintApiSupport.PHOTOS).file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)))),
                new Action("take an upload back", either, id -> delete(ComplaintApiSupport.PHOTOS + "/" + id)),
                new Action("open a photo of mine", Permission.COMPLAINTS_OWN, id -> get(mine + "/" + id + "/photos/" + id)),
                new Action("take a photo of mine away", Permission.COMPLAINTS_OWN, id -> delete(mine + "/" + id + "/photos/" + id).header("Idempotency-Key", UUID.randomUUID())),
                new Action("open a photo", Permission.COMPLAINTS_MANAGE, id -> get(all + "/" + id + "/photos/" + id)));
    }

    private static MockHttpServletRequestBuilder step(MockHttpServletRequestBuilder request, String body) {
        return json(request.header("Idempotency-Key", UUID.randomUUID()), body);
    }

    /** No address of complaints without a line above. */
    @Test
    void everyEndpointIsInTheMatrix() {
        assertThat(mappings.getHandlerMethods().keySet().stream().filter(i -> i.getPatternValues().stream().anyMatch(p -> p.contains("complaint")))).hasSize(actions().size());
    }
}
