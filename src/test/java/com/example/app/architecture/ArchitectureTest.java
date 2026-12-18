package com.example.app.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.example.app.shared.model.Role;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.MappedSuperclass;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.data.repository.Repository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Las reglas de la arquitectura, comprobadas en cada ./mvnw verify.
 *
 * Sin este test la arquitectura es una costumbre: cualquiera (persona o IA) puede inyectar el
 * repository en el controller, o hacer que una funcionalidad use las clases internas de otra, y el
 * código compila. Con él, el build falla y el mensaje dice qué clase se saltó qué regla.
 *
 * Estructura que se vigila:
 *   com.example.app
 *   ├── Application
 *   ├── <funcionalidad>/   controller · service · model · repository · entity · dto · mapper · exception · config
 *   │                        api (lo único que ven las demás) · listener · job · client · demo (datos de ejemplo, ADR 0011)
 *   └── shared/              model · exception · pagination · web · config · security · entity · repository.jpa · job
 *                            (no conoce ninguna funcionalidad)
 *
 * Las reglas de capas usan patrones como ..service..: valen igual para
 * orders.service que para la próxima funcionalidad, sin tocar este archivo.
 */
@AnalyzeClasses(packages = ArchitectureTest.ROOT, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT = "com.example.app";

    // ───────────────────────────── 1. funcionalidades y shared ─────────────────────────────

    @ArchTest
    static final ArchRule las_funcionalidades_solo_se_ven_por_su_api = slices().matching(ROOT + ".(*)..")
            .namingSlices("$1")
            .should()
            .notDependOnEachOther()
            .ignoreDependency(alwaysTrue(), resideInAPackage(ROOT + ".shared.."))
            .ignoreDependency(alwaysTrue(), resideInAPackage(ROOT + ".*.api.."))
            .because("cada funcionalidad se puede entender, cambiar o borrar sola: de otra solo se usa su API"
                    + " pública (<funcionalidad>.api: interfaces y eventos); lo común va en shared (ADR 0007)");

    @ArchTest
    static final ArchRule las_funcionalidades_no_forman_ciclos = slices().matching(ROOT + ".(*)..")
            .namingSlices("$1")
            .should()
            .beFreeOfCycles()
            .because("si A usa la API de B y B la de A, ninguna se puede cambiar sola: uno de los dos lados"
                    + " pasa a escuchar un evento");

    @ArchTest
    static final ArchRule la_api_publica_es_java_puro = classes()
            .that()
            .resideInAPackage("..api..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", ROOT + ".*.api..", ROOT + ".shared.model..")
            .andShould(serInterfazRecordOEnum())
            .because("la API la usan otras funcionalidades: si arrastrara el model, Spring o JPA, cambiar"
                    + " cualquiera de ellos rompería a todas");

    @ArchTest
    static final ArchRule shared_no_conoce_ninguna_funcionalidad = noClasses()
            .that()
            .resideInAPackage(ROOT + ".shared..")
            .should()
            .dependOnClassesThat(resideInAPackage(ROOT + "..")
                    .and(resideInAPackage(ROOT + ".shared..").negate()))
            .because("shared lo usan todas las funcionalidades: si conociera una, todas dependerían de ella");

    @ArchTest
    static final ArchRule en_la_raiz_solo_esta_application = classes()
            .that()
            .resideInAPackage(ROOT)
            .should()
            .haveSimpleName("Application")
            .because("todo el código vive en shared o en una funcionalidad");

    @ArchTest
    static final ArchRule cada_clase_vive_en_una_capa_conocida = classes()
            .that()
            .resideInAPackage(ROOT + ".*..")
            .should()
            .resideInAnyPackage(
                    "..controller..",
                    "..service..",
                    "..repository..",
                    "..entity..",
                    "..model..",
                    "..exception..",
                    "..dto..",
                    "..mapper..",
                    "..config..",
                    "..web..",
                    "..pagination..",
                    "..security..",
                    "..api..",
                    "..listener..",
                    "..job..",
                    "..client..",
                    "..demo..")
            .because("dentro de una funcionalidad (o de shared) cada clase va en el paquete de su capa");

    // ───────────────────────────── 2. quién puede usar a quién ─────────────────────────────

    // spotless:off  (una capa por línea se lee mejor que el formato automático)
    @ArchTest
    static final ArchRule cada_capa_solo_usa_las_de_abajo = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Controller").definedBy("..controller..")
            .layer("Web").definedBy("..web..")
            .layer("Service").definedBy("..service..")
            .layer("Repository").definedBy("..repository..")
            .layer("Entity").definedBy("..entity..")
            .layer("Model").definedBy("..model..")
            .layer("Exception").definedBy("..exception..")
            .layer("Dto").definedBy("..dto..")
            .layer("Mapper").definedBy("..mapper..")
            .layer("Config").definedBy("..config..")
            .layer("Pagination").definedBy("..pagination..")
            .layer("Security").definedBy("..security..")
            .layer("Api").definedBy("..api..")
            .layer("Listener").definedBy("..listener..")
            .layer("Job").definedBy("..job..")
            .layer("Client").definedBy("..client..")
            .layer("Demo").definedBy("..demo..")

            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Web").mayNotBeAccessedByAnyLayer()
            .whereLayer("Listener").mayNotBeAccessedByAnyLayer()
            .whereLayer("Job").mayNotBeAccessedByAnyLayer()
            .whereLayer("Demo").mayNotBeAccessedByAnyLayer()
            .whereLayer("Config").mayOnlyBeAccessedByLayers("Controller", "Web", "Service", "Repository", "Client", "Job")
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller", "Config", "Listener", "Job", "Demo")
            .whereLayer("Api").mayOnlyBeAccessedByLayers("Service", "Mapper", "Listener", "Config", "Demo")
            .whereLayer("Client").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Mapper").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Entity").mayOnlyBeAccessedByLayers("Repository")
            .whereLayer("Model").mayOnlyBeAccessedByLayers("Service", "Mapper", "Repository", "Security", "Config", "Api", "Client", "Demo")
            .whereLayer("Dto").mayOnlyBeAccessedByLayers("Controller", "Service", "Mapper", "Config", "Demo")
            .whereLayer("Exception").mayOnlyBeAccessedByLayers("Model", "Service", "Controller", "Repository", "Mapper", "Web", "Client")
            .whereLayer("Pagination").mayOnlyBeAccessedByLayers("Controller", "Web", "Config", "Service", "Repository", "Mapper", "Demo")
            .whereLayer("Security").mayOnlyBeAccessedByLayers("Config", "Service", "Web", "Repository", "Listener", "Job", "Demo")
            .because("Controller/Listener/Job/Demo → Service → Repository/Client → Entity: ninguna capa se salta la"
                    + " siguiente ni llama hacia arriba; de otra funcionalidad solo se usa su api");
    // spotless:on

    @ArchTest
    static final ArchRule el_controller_no_ve_ni_repository_ni_entity_ni_model = noClasses()
            .that()
            .resideInAPackage("..controller..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..repository..", "..entity..", "..model..")
            .because(
                    "el controller habla con el service, con DTOs y con PageQuery/PageResult; el resto está detrás del service");

    @ArchTest
    static final ArchRule el_controller_no_ve_las_implementaciones = noClasses()
            .that()
            .resideInAPackage("..controller..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..service.impl..")
            .because(
                    "service.impl guarda las implementaciones de las interfaces de un service: detalles que el controller no necesita");

    // ───────────────────────── 3. la base de datos se puede cambiar ─────────────────────────

    @ArchTest
    static final ArchRule el_service_no_ve_la_implementacion_del_repository = noClasses()
            .that()
            .resideInAPackage("..service..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "..repository.jpa..", "..entity..", "org.springframework.data..", "jakarta.persistence..")
            .because("el service usa la interfaz del repository; JPA es un detalle que se puede reemplazar");

    @ArchTest
    static final ArchRule el_contrato_del_repository_es_java_puro = classes()
            .that()
            .resideInAPackage("..repository")
            .should()
            .beInterfaces()
            .andShould()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..model..", "..pagination..", "..repository")
            .because("la interfaz habla en términos del model y de la paginación propia: "
                    + "ninguna base de datos (ni Spring Data) se cuela en el contrato");

    // ───────────────────────── 4. model y paginación son puros ─────────────────────────────────

    @ArchTest
    static final ArchRule el_model_solo_conoce_java = classes()
            .that()
            .resideInAPackage("..model..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..model..", "..exception..")
            .because("las reglas de negocio no dependen de Spring, de JPA ni de la web");

    @ArchTest
    static final ArchRule las_excepciones_solo_conocen_java = classes()
            .that()
            .resideInAPackage("..exception..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..exception..")
            .because("las lanza el model y las lee shared.web: no pueden atar a ninguno de los dos");

    @ArchTest
    static final ArchRule el_model_no_tiene_setters = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .resideInAPackage("..model..")
            .should()
            .haveNameMatching("set[A-Z].*")
            .because("el estado solo cambia con métodos de negocio (confirm(), cancel()...) que comprueban las reglas");

    @ArchTest
    static final ArchRule la_paginacion_solo_conoce_java = classes()
            .that()
            .resideInAPackage("..pagination..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..pagination..")
            .because("PageQuery y PageResult viajan del controller al repository sin atar a nadie a Spring Data");

    // ───────────────────────────── 5. cada capa tiene su forma ─────────────────────────────

    @ArchTest
    static final ArchRule los_rest_controller_viven_en_controller = classes()
            .that()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage("..controller..")
            .andShould()
            .haveSimpleNameEndingWith("Controller");

    @ArchTest
    static final ArchRule las_clases_de_service_son_service = classes()
            .that()
            .resideInAPackage("..service")
            .and()
            .areTopLevelClasses() // los records privados auxiliares de un service no son services
            .and()
            .areNotInterfaces()
            .should()
            .beAnnotatedWith(Service.class)
            .because("un service con una sola forma de hacerse es una clase sin interfaz (OrderService); "
                    + "una interfaz con varias implementaciones posibles va con ellas en service.impl"
                    + " (si es para un sistema externo, es un client)");

    @ArchTest
    static final ArchRule las_implementaciones_son_service_y_terminan_en_impl = classes()
            .that()
            .resideInAPackage("..service.impl..")
            .should()
            .beAnnotatedWith(Service.class)
            .andShould()
            .haveSimpleNameEndingWith("Impl")
            .allowEmptyShould(true); // hoy no hay ninguna: la regla dice cómo se escriben cuando haga falta

    @ArchTest
    static final ArchRule spring_data_solo_en_repository_jpa = classes()
            .that()
            .areAssignableTo(Repository.class)
            .should()
            .resideInAPackage("..repository.jpa..")
            .because("las interfaces de Spring Data son la implementación JPA, no el contrato que usa el service");

    @ArchTest
    static final ArchRule las_entity_son_tablas_jpa = classes()
            .that()
            .resideInAPackage("..entity..")
            .should()
            .beAnnotatedWith(Entity.class)
            .orShould()
            .beAnnotatedWith(Embeddable.class)
            .orShould()
            .beAnnotatedWith(MappedSuperclass.class)
            .because("una entity es una tabla, una parte de una tabla o columnas comunes a varias (AuditedEntity)");

    @ArchTest
    static final ArchRule jpa_solo_en_entity_y_repository = noClasses()
            .that()
            .resideOutsideOfPackages("..entity..", "..repository..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("jakarta.persistence..")
            .because("las anotaciones de JPA describen tablas: fuera de entity no pintan nada");

    @ArchTest
    static final ArchRule los_dto_son_records = classes()
            .that()
            .resideInAPackage("..dto..")
            .should()
            .beAssignableTo(Record.class)
            .because("un DTO solo transporta datos: inmutable y sin lógica");

    // ───────────────────────────── 6. buenas prácticas de Spring ─────────────────────────────

    @ArchTest
    static final ArchRule las_propiedades_son_records_validados_en_config = classes()
            .that()
            .areAnnotatedWith(ConfigurationProperties.class)
            .should()
            .resideInAPackage("..config..")
            .andShould()
            .beAssignableTo(Record.class)
            .andShould()
            .beAnnotatedWith(Validated.class)
            .because("las propiedades propias son records inmutables y se validan al arrancar");

    @ArchTest
    static final ArchRule sin_value_usar_propiedades_tipadas = noClasses()
            .should()
            .dependOnClassesThat()
            .belongToAnyOf(Value.class)
            .because("@Value lee claves sueltas sin validar; usa un record @ConfigurationProperties en config");

    @ArchTest
    static final ArchRule transacciones_solo_en_service_clases = noClasses()
            .that()
            .resideOutsideOfPackage("..service..")
            .should()
            .beAnnotatedWith(Transactional.class)
            .because("la transacción empieza y termina en el service, que es quien sabe qué es 'una operación'");

    @ArchTest
    static final ArchRule transacciones_solo_en_service_metodos = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackage("..service..")
            .should()
            .beAnnotatedWith(Transactional.class)
            .because("la transacción empieza y termina en el service, que es quien sabe qué es 'una operación'");

    @ArchTest
    static final ArchRule sin_inyeccion_por_campo = NO_CLASSES_SHOULD_USE_FIELD_INJECTION.because(
            "con inyección por constructor las dependencias son obligatorias y los tests no necesitan Spring");

    // ───────────────────────────── 7. errores ─────────────────────────────

    @ArchTest
    static final ArchRule las_excepciones_de_persistencia_no_suben_de_repository = noClasses()
            .that()
            .resideInAnyPackage("..controller..", "..service..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework.dao..")
            .because("las excepciones de persistencia se traducen en repository.jpa a excepciones propias");

    @ArchTest
    static final ArchRule solo_shared_web_convierte_excepciones_en_http = classes()
            .that()
            .areAnnotatedWith(RestControllerAdvice.class)
            .should()
            .resideInAPackage(ROOT + ".shared.web..")
            .because(
                    "un solo handler global; cada funcionalidad hereda de NotFoundException, ConflictException o BusinessException");

    @ArchTest
    static final ArchRule las_excepciones_propias_heredan_de_application_exception = classes()
            .that()
            .resideInAPackage("..exception..")
            .and()
            .areAssignableTo(RuntimeException.class)
            .should()
            .beAssignableTo(ROOT + ".shared.exception.ApplicationException")
            .because("así GlobalExceptionHandler sabe qué código HTTP devolver sin conocer la funcionalidad");

    // ───────────────────────────── 8. seguridad ─────────────────────────────

    @ArchTest
    static final ArchRule todo_endpoint_declara_quien_puede_llamarlo = methods()
            .that()
            .arePublic()
            .and()
            .areDeclaredInClassesThat()
            .areAnnotatedWith(RestController.class)
            .should()
            .beAnnotatedWith(PreAuthorize.class)
            .because("denegar por defecto: el permiso va junto a la ruta, y olvidarlo hace fallar el build en vez"
                    + " de dejar abierta una operación (\"isAuthenticated()\" si basta con un token, ADR 0016)");

    @ArchTest
    static final ArchRule un_service_declara_permisos_solo_en_lo_que_no_entra_por_http = methods()
            .that()
            .arePublic()
            .and()
            .areDeclaredInClassesThat()
            .areAnnotatedWith(Service.class)
            .should(llevarPermisoSoloSiNoEntraPorHttp())
            .because("lo que entra por HTTP ya lo protege su controller; lo que llaman una tarea, un listener,"
                    + " otra funcionalidad (api) o Spring Security (shared.security) no pasa por él (ADR 0016)");

    @ArchTest
    static final ArchRule los_roles_de_preauthorize_existen = methods()
            .that()
            .areAnnotatedWith(PreAuthorize.class)
            .should(nombrarSoloRolesQueExisten())
            .because("un rol mal escrito en hasRole('...') no da error: deja a todos sin acceso sin avisar");

    @ArchTest
    static final ArchRule preauthorize_solo_en_metodos = noClasses()
            .should()
            .beAnnotatedWith(PreAuthorize.class)
            .because("el permiso de cada operación se lee en su método, no en la cabecera de la clase");

    @ArchTest
    static final ArchRule preauthorize_solo_en_controller_y_service = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackages("..controller..", "..service..")
            .should()
            .beAnnotatedWith(PreAuthorize.class)
            .because("cada puerta declara su permiso: el controller para HTTP y el service para lo demás (ADR 0016)");

    /** Por nombre: jakarta.annotation-api no es una dependencia del proyecto. */
    private static final String ROLES_ALLOWED = "jakarta.annotation.security.RolesAllowed";

    @ArchTest
    static final ArchRule un_solo_estilo_de_permisos_clases = noClasses()
            .should()
            .beAnnotatedWith(Secured.class)
            .orShould()
            .beAnnotatedWith(ROLES_ALLOWED)
            .because("solo @PreAuthorize; @Secured y @RolesAllowed están apagados y se ignorarían sin avisar");

    @ArchTest
    static final ArchRule un_solo_estilo_de_permisos_metodos = noMethods()
            .should()
            .beAnnotatedWith(Secured.class)
            .orShould()
            .beAnnotatedWith(ROLES_ALLOWED)
            .because("solo @PreAuthorize; @Secured y @RolesAllowed están apagados y se ignorarían sin avisar");

    @ArchTest
    static final ArchRule solo_shared_security_lee_el_contexto_de_seguridad = noClasses()
            .that()
            .resideOutsideOfPackage(ROOT + ".shared.security..")
            .should()
            .dependOnClassesThat()
            .belongToAnyOf(SecurityContextHolder.class)
            .because("los services piden el usuario a CurrentUser: así se prueban con un mock, sin Spring Security");

    // ─────────────────────── 9. eventos, tareas y sistemas externos ───────────────────────

    @ArchTest
    static final ArchRule los_listeners_de_eventos_viven_en_listener = methods()
            .that()
            .areMetaAnnotatedWith(EventListener.class)
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage("..listener..")
            .because("un listener es un punto de entrada, como un controller: se encuentra en un solo sitio y"
                    + " solo llama al service");

    @ArchTest
    static final ArchRule las_tareas_programadas_viven_en_job = classes()
            .that()
            .implement(SchedulingConfigurer.class)
            .should()
            .resideInAPackage("..job..")
            .because("una tarea programada es un punto de entrada sin petición: vive en job y llama al service"
                    + " como la aplicación (RunAs.system)");

    @ArchTest
    static final ArchRule scheduled_solo_en_job = methods()
            .that()
            .areAnnotatedWith(Scheduled.class)
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage("..job..")
            .allowEmptyShould(true) // las de la plantilla usan SchedulingConfigurer, con intervalos tipados
            .because("una tarea programada es un punto de entrada sin petición: vive en job");

    @ArchTest
    static final ArchRule los_datos_de_ejemplo_viven_en_demo = classes()
            .that()
            .implement(CommandLineRunner.class)
            .or()
            .implement(ApplicationRunner.class)
            .should()
            .resideInAPackage("..demo..")
            .because("lo que corre al arrancar carga datos de ejemplo o de prueba: vive en demo, separado de la"
                    + " configuración, y se borra antes de producción (ADR 0011)");

    @ArchTest
    static final ArchRule el_contrato_del_client_es_java_puro = classes()
            .that()
            .resideInAPackage("..client")
            .should()
            .beInterfaces()
            .andShould()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..model..", "..client")
            .because("el service habla con un sistema externo en términos del model; HTTP es un detalle de"
                    + " client.http, como JPA lo es de repository.jpa");

    @ArchTest
    static final ArchRule el_service_no_ve_la_implementacion_del_client = noClasses()
            .that()
            .resideInAPackage("..service..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..client.*..", "org.springframework.web.client..", "org.springframework.web.service..")
            .because("el service usa la interfaz del client; la librería HTTP y el proveedor se pueden cambiar");

    @ArchTest
    static final ArchRule los_errores_http_no_salen_del_client = noClasses()
            .that()
            .resideOutsideOfPackage("..client..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.web.client..")
            .because("client.http traduce los errores HTTP a excepciones propias (ExternalServiceException)");

    /** Interfaz (un contrato como ProductCatalog), record (un dato o un evento) o enum. */
    private static ArchCondition<JavaClass> serInterfazRecordOEnum() {
        return new ArchCondition<>("ser una interfaz, un record o un enum") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (!javaClass.isInterface() && !javaClass.isRecord() && !javaClass.isEnum()) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " no es una interfaz, un record ni un enum"));
                }
            }
        };
    }

    /**
     * Un método de service lleva @PreAuthorize si, y solo si, se llama sin pasar por HTTP: lo llama
     * una tarea (job) o un listener, o su clase implementa una api o un puerto de shared.security.
     * Los datos de ejemplo (demo) no cuentan: solo corren en desarrollo.
     */
    private static ArchCondition<JavaMethod> llevarPermisoSoloSiNoEntraPorHttp() {
        return new ArchCondition<>("llevar @PreAuthorize solo si se llama sin pasar por HTTP") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean internal = method.getOwner().getAllRawInterfaces().stream()
                                .map(JavaClass::getPackageName)
                                .anyMatch(name -> name.endsWith(".api") || name.equals(ROOT + ".shared.security"))
                        || method.getAccessesToSelf().stream()
                                .map(access -> access.getOriginOwner().getPackageName())
                                .anyMatch(name -> name.endsWith(".job") || name.endsWith(".listener"));
                boolean annotated = method.isAnnotatedWith(PreAuthorize.class);
                if (internal && !annotated) {
                    events.add(SimpleConditionEvent.violated(
                            method,
                            method.getFullName() + " se llama sin pasar por HTTP y no declara quién puede llamarlo"));
                } else if (!internal && annotated) {
                    events.add(SimpleConditionEvent.violated(
                            method,
                            method.getFullName() + " solo se llama por HTTP: su @PreAuthorize va en el controller"));
                }
            }
        };
    }

    /** Cada nombre entre comillas de hasRole('...') o hasAnyRole('...', '...') es una constante de Role. */
    private static ArchCondition<JavaMethod> nombrarSoloRolesQueExisten() {
        Pattern roleCall = Pattern.compile("has(?:Any)?Role\\(([^)]*)\\)");
        Pattern quoted = Pattern.compile("'([^']*)'");
        Set<String> known = Arrays.stream(Role.values()).map(Enum::name).collect(Collectors.toSet());
        return new ArchCondition<>("nombrar solo roles que existen en Role " + known) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                String expression =
                        method.getAnnotationOfType(PreAuthorize.class).value();
                Matcher calls = roleCall.matcher(expression);
                while (calls.find()) {
                    Matcher names = quoted.matcher(calls.group(1));
                    while (names.find()) {
                        String role = names.group(1);
                        if (!known.contains(role)) {
                            events.add(SimpleConditionEvent.violated(
                                    method,
                                    "%s usa el rol '%s', que no existe en Role".formatted(method.getFullName(), role)));
                        }
                    }
                }
            }
        };
    }
}
