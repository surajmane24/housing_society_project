package com.hsp.people.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.people.entity.Member;
import java.util.UUID;

public interface MemberRepository extends HspRepository<Member, UUID> {}
