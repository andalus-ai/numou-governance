package tech.kayys.numou.governance.adapter.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tech.kayys.numou.governance.domain.*;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PostgresGovernanceParticipationCommandRepositoryIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private DataSource dataSource;
    private PostgresGovernanceParticipationCommandRepository repository;

    @BeforeEach void setUp() throws Exception {
        PGSimpleDataSource ds=new PGSimpleDataSource();ds.setURL(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());ds.setPassword(POSTGRES.getPassword());dataSource=ds;
        applyMigrations();repository=new PostgresGovernanceParticipationCommandRepository(dataSource);
    }

    @Test void appendsConflictSnapshotsAndRejectsStaleRevision() {
        Instant from=Instant.parse("2026-01-01T00:00:00Z");UUID id=UUID.randomUUID();
        var declaration=new ConflictOfInterest(id,new ActorRef("actor-1"),new SubjectRef("venture","v-1"),
                "APPROVE","case-1",ConflictOfInterest.Status.DECLARED,from,null);
        assertEquals(1,repository.declareConflict("tenant-a",declaration));
        assertEquals(2,repository.transitionConflict("tenant-a",id,1,ConflictOfInterest.Status.CONFIRMED));
        assertThrows(PostgresGovernanceParticipationCommandRepository.OptimisticParticipationRevisionException.class,
                ()->repository.transitionConflict("tenant-a",id,1,ConflictOfInterest.Status.RESOLVED));
        assertEquals(2,count("governance.conflict_of_interest_revision","conflict_id",id));
        assertEquals(0,countTenant("governance.conflict_of_interest","tenant-b","conflict_id",id));
    }

    @Test void appendsRecusalSnapshotsAndKeepsTenantBoundary() {
        Instant from=Instant.parse("2026-01-01T00:00:00Z");UUID id=UUID.randomUUID();
        var declaration=new Recusal(id,new ActorRef("actor-1"),"case-1",new SubjectRef("venture","v-1"),
                "APPROVE","Declared by subject",from,null,Recusal.Status.ACTIVE);
        assertEquals(1,repository.declareRecusal("tenant-a",declaration));
        assertEquals(2,repository.transitionRecusal("tenant-a",id,1,Recusal.Status.WITHDRAWN));
        assertThrows(PostgresGovernanceParticipationCommandRepository.OptimisticParticipationRevisionException.class,
                ()->repository.transitionRecusal("tenant-b",id,2,Recusal.Status.EXPIRED));
        assertEquals(2,count("governance.recusal_revision","recusal_id",id));
    }

    private int count(String table,String column,UUID id){
        try(Connection c=dataSource.getConnection();var s=c.prepareStatement("SELECT count(*) FROM "+table+" WHERE "+column+"=?")){
            s.setObject(1,id);try(var r=s.executeQuery()){r.next();return r.getInt(1);}
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private int countTenant(String table,String tenant,String column,UUID id){
        try(Connection c=dataSource.getConnection();var s=c.prepareStatement("SELECT count(*) FROM "+table+" WHERE tenant_id=? AND "+column+"=?")){
            s.setString(1,tenant);s.setObject(2,id);try(var r=s.executeQuery()){r.next();return r.getInt(1);}
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private void applyMigrations() throws Exception {
        for(String path:List.of("/db/migration/V1__governance_body_profile.sql",
                "/db/migration/V2__governance_authority_read_model.sql",
                "/db/migration/V3__governance_participation_safeguards.sql",
                "/db/migration/V4__governance_case_lifecycle.sql",
                "/db/migration/V5__governance_participation_write_history.sql")){
            String sql;
            try(InputStream in=getClass().getResourceAsStream(path)){
                if(in==null)throw new IllegalStateException("missing "+path);
                sql=new String(in.readAllBytes(),StandardCharsets.UTF_8);
            }
            try(Connection c=dataSource.getConnection();Statement s=c.createStatement()){
                if(path.contains("V1__"))s.execute("DROP SCHEMA IF EXISTS governance CASCADE");
                for(String statement:sql.split(";"))if(!statement.isBlank())s.execute(statement.strip());
            }
        }
    }
}
