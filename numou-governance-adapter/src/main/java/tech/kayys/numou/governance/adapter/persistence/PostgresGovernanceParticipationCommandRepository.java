package tech.kayys.numou.governance.adapter.persistence;

import tech.kayys.numou.governance.application.GovernanceParticipationCommandRepository;
import tech.kayys.numou.governance.domain.ConflictOfInterest;
import tech.kayys.numou.governance.domain.Recusal;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Objects;
import java.util.UUID;

/** PostgreSQL command adapter with compare-and-set status transitions and append-only snapshots. */
public final class PostgresGovernanceParticipationCommandRepository
        implements GovernanceParticipationCommandRepository {
    private final DataSource dataSource;

    public PostgresGovernanceParticipationCommandRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public int declareConflict(String tenant, ConflictOfInterest v) {
        requireTenant(tenant); Objects.requireNonNull(v, "declaration");
        return transaction(c -> {
            try (PreparedStatement s = c.prepareStatement("""
                INSERT INTO governance.conflict_of_interest
                (tenant_id, conflict_id, actor, related_subject_type, related_subject_value,
                 decision_type, governance_case_id, status, valid_from, valid_until, revision)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                """)) {
                int i=1; s.setString(i++,tenant); s.setObject(i++,v.id()); s.setString(i++,v.actor().value());
                nullable(s,i++,v.relatedSubject()==null?null:v.relatedSubject().type());
                nullable(s,i++,v.relatedSubject()==null?null:v.relatedSubject().value());
                nullable(s,i++,v.decisionType()); nullable(s,i++,v.governanceCaseId());
                s.setString(i++,v.status().name()); s.setTimestamp(i++,Timestamp.from(v.validFrom()));
                timestamp(s,i,v.validUntil()); s.executeUpdate();
            }
            snapshotConflict(c,tenant,v,1);
            return 1;
        });
    }

    @Override
    public int transitionConflict(String tenant, UUID id, int expected, ConflictOfInterest.Status status) {
        requireTenant(tenant); Objects.requireNonNull(id); Objects.requireNonNull(status);
        return transaction(c -> {
            try (PreparedStatement s=c.prepareStatement("""
                UPDATE governance.conflict_of_interest SET status=?, revision=revision+1, updated_at=now()
                 WHERE tenant_id=? AND conflict_id=? AND revision=?
                   AND ((? = 'CONFIRMED' AND status = 'DECLARED')
                     OR (? IN ('RESOLVED','DISMISSED') AND status IN ('DECLARED','CONFIRMED')))
                RETURNING actor, related_subject_type, related_subject_value, decision_type,
                          governance_case_id, valid_from, valid_until, revision
                """)) {
                s.setString(1,status.name()); s.setString(2,tenant); s.setObject(3,id); s.setInt(4,expected);
                s.setString(5,status.name()); s.setString(6,status.name());
                try(ResultSet r=s.executeQuery()) {
                    if(!r.next()) throw new OptimisticParticipationRevisionException("conflict",id,expected);
                    ConflictOfInterest v=new ConflictOfInterest(id,new tech.kayys.numou.governance.domain.ActorRef(r.getString(1)),
                        subject(r.getString(2),r.getString(3)),r.getString(4),r.getString(5),status,
                        r.getTimestamp(7)==null? r.getTimestamp(6).toInstant():r.getTimestamp(6).toInstant(),
                        r.getTimestamp(7)==null?null:r.getTimestamp(7).toInstant());
                    int revision=r.getInt(8); snapshotConflict(c,tenant,v,revision); return revision;
                }
            }
        });
    }

    @Override
    public int declareRecusal(String tenant, Recusal v) {
        requireTenant(tenant); Objects.requireNonNull(v, "declaration");
        return transaction(c -> {
            try(PreparedStatement s=c.prepareStatement("""
                INSERT INTO governance.recusal
                (tenant_id,recusal_id,actor,governance_case_id,governed_subject_type,governed_subject_value,
                 decision_type,reason,valid_from,valid_until,status,revision)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,1)
                """)) {
                int i=1;s.setString(i++,tenant);s.setObject(i++,v.id());s.setString(i++,v.actor().value());
                nullable(s,i++,v.governanceCaseId());nullable(s,i++,v.governedSubject()==null?null:v.governedSubject().type());
                nullable(s,i++,v.governedSubject()==null?null:v.governedSubject().value());
                nullable(s,i++,v.decisionType());s.setString(i++,v.reason());s.setTimestamp(i++,Timestamp.from(v.validFrom()));
                timestamp(s,i++,v.validUntil());s.setString(i,v.status().name());s.executeUpdate();
            }
            snapshotRecusal(c,tenant,v,1); return 1;
        });
    }

    @Override
    public int transitionRecusal(String tenant, UUID id, int expected, Recusal.Status status) {
        requireTenant(tenant); Objects.requireNonNull(id); Objects.requireNonNull(status);
        return transaction(c -> {
            try(PreparedStatement s=c.prepareStatement("""
                UPDATE governance.recusal SET status=?,revision=revision+1,updated_at=now()
                 WHERE tenant_id=? AND recusal_id=? AND revision=?
                   AND status = 'ACTIVE' AND ? IN ('WITHDRAWN','EXPIRED')
                RETURNING actor,governance_case_id,governed_subject_type,governed_subject_value,
                          decision_type,reason,valid_from,valid_until,revision
                """)) {
                s.setString(1,status.name());s.setString(2,tenant);s.setObject(3,id);s.setInt(4,expected);s.setString(5,status.name());
                try(ResultSet r=s.executeQuery()) {
                    if(!r.next()) throw new OptimisticParticipationRevisionException("recusal",id,expected);
                    Recusal v=new Recusal(id,new tech.kayys.numou.governance.domain.ActorRef(r.getString(1)),
                        r.getString(2),subject(r.getString(3),r.getString(4)),r.getString(5),r.getString(6),
                        r.getTimestamp(7).toInstant(),r.getTimestamp(8)==null?null:r.getTimestamp(8).toInstant(),status);
                    int revision=r.getInt(9);snapshotRecusal(c,tenant,v,revision);return revision;
                }
            }
        });
    }

    private static void snapshotConflict(Connection c,String t,ConflictOfInterest v,int rev)throws SQLException{
        try(PreparedStatement s=c.prepareStatement("""
          INSERT INTO governance.conflict_of_interest_revision
          (tenant_id,conflict_id,revision,actor,related_subject_type,related_subject_value,
           decision_type,governance_case_id,status,valid_from,valid_until)
          VALUES (?,?,?,?,?,?,?,?,?,?,?)
          """)){
            int i=1;s.setString(i++,t);s.setObject(i++,v.id());s.setInt(i++,rev);s.setString(i++,v.actor().value());
            nullable(s,i++,v.relatedSubject()==null?null:v.relatedSubject().type());
            nullable(s,i++,v.relatedSubject()==null?null:v.relatedSubject().value());
            nullable(s,i++,v.decisionType());nullable(s,i++,v.governanceCaseId());s.setString(i++,v.status().name());
            s.setTimestamp(i++,Timestamp.from(v.validFrom()));timestamp(s,i,v.validUntil());s.executeUpdate();
        }
    }
    private static void snapshotRecusal(Connection c,String t,Recusal v,int rev)throws SQLException{
        try(PreparedStatement s=c.prepareStatement("""
          INSERT INTO governance.recusal_revision
          (tenant_id,recusal_id,revision,actor,governance_case_id,governed_subject_type,
           governed_subject_value,decision_type,reason,valid_from,valid_until,status)
          VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
          """)){
            int i=1;s.setString(i++,t);s.setObject(i++,v.id());s.setInt(i++,rev);s.setString(i++,v.actor().value());
            nullable(s,i++,v.governanceCaseId());nullable(s,i++,v.governedSubject()==null?null:v.governedSubject().type());
            nullable(s,i++,v.governedSubject()==null?null:v.governedSubject().value());nullable(s,i++,v.decisionType());
            s.setString(i++,v.reason());s.setTimestamp(i++,Timestamp.from(v.validFrom()));timestamp(s,i++,v.validUntil());
            s.setString(i,v.status().name());s.executeUpdate();
        }
    }
    private interface SqlWork<T>{T run(Connection c)throws SQLException;}
    private <T>T transaction(SqlWork<T> work){
        try(Connection c=dataSource.getConnection()){
            c.setAutoCommit(false);
            try{T result=work.run(c);c.commit();return result;}
            catch(RuntimeException|SQLException e){c.rollback();if(e instanceof RuntimeException re)throw re;throw new IllegalStateException("governance participation persistence failed",e);}
        }catch(SQLException e){throw new IllegalStateException("governance participation transaction failed",e);}
    }
    private static void nullable(PreparedStatement s,int i,String v)throws SQLException{if(v==null)s.setNull(i,java.sql.Types.VARCHAR);else s.setString(i,v);}
    private static void timestamp(PreparedStatement s,int i,java.time.Instant v)throws SQLException{if(v==null)s.setNull(i,java.sql.Types.TIMESTAMP_WITH_TIMEZONE);else s.setTimestamp(i,Timestamp.from(v));}
    private static tech.kayys.numou.governance.domain.SubjectRef subject(String t,String v){return t==null?null:new tech.kayys.numou.governance.domain.SubjectRef(t,v);}
    private static void requireTenant(String t){if(t==null||t.isBlank())throw new IllegalArgumentException("tenantId must not be blank");}
    public static final class OptimisticParticipationRevisionException extends IllegalStateException{
        public OptimisticParticipationRevisionException(String type,UUID id,int expected){super("stale "+type+" revision for "+id+"; expected "+expected);}
    }
}
