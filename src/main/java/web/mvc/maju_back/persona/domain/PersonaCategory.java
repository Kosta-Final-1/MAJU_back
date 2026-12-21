package web.mvc.maju_back.persona.domain;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(
        name = "persona_categories",
        schema = "public",
        check = @CheckConstraint(name = "ck_persona_categories_status",
                constraint = "status IN ('PERSONALITY', 'RELATIONSHIP', 'SPEECH')")
)
@Getter
public class PersonaCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PersonaCategoryStatus status;

    protected PersonaCategory() {
    }

    public PersonaCategory(String name, String description, PersonaCategoryStatus status) {
        this.name = name;
        this.description = description;
        this.status = status;
    }
}
