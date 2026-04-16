package com.sindocker.sindocker.mediano.services;

import com.sindocker.sindocker.exception.NameException;
import com.sindocker.sindocker.mediano.dao.IMedianoDao;
import com.sindocker.sindocker.mediano.dto.MedianoDTO;
import com.sindocker.sindocker.mediano.models.Mediano;
import com.sindocker.sindocker.photo.dao.IPhotosDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class ServiceMedianoTest {

    @Mock //We mock the data access object or repository, we create a FAKE object as we know it because fr unit testing we don't actually want to hit the database but to test the actual logic, we control it's behavior with when().thenReturn()
    private IMedianoDao medianoDao;

    @Mock
    private IPhotosDao photosDao;

    @InjectMocks //mockito creates a real instance of service mediano, and it passes the mock field above to its constructor, which gives us a real service with fake dependencies
    private ServiceMediano serviceMediano;

    @BeforeEach //JUnit runs this method BEFORE every single @Test. MockitoAnnotations.openMocks(this) reads the @Mock and @InjectMocks annotations and initializes them. Without this all mock would be null
    void setUp(){
        MockitoAnnotations.openMocks(this);
    }

    //El nombre de los test debe seguir el patron methodName_shouldDoX_whenConditionY

    // ── TEST 1 ───────────────────────────────────────────────
    // WHAT: getMedianos() maps entities to DTOs correctly
    // WHY:  The service must convert Mediano → MedianoDTO.
    //       If mapping logic is wrong (e.g. fields swapped),
    //       the API returns bad data. This catches that.
    // ─────────────────────────────────────────────────────────
    @Test
    void getMedianos_ShouldReturnMappedDTOs_whenMedianosExist(){
        //Arrange: creamos fake mediano entites para cuando decimos que medianoExist
        Mediano mediano = new Mediano();
        mediano.setName("abuela");
        mediano.setHeight(139);
        mediano.setEmail("abuela@gmail.com");

        //Como ya dijimos nuestro repostorio o data acccess object es un mock, por ende solo devuelves objetos nulos o ceros, le tenemos que decir entonces que deberia retornar
        when(medianoDao.findAll()).thenReturn(List.of(mediano));

        //ACT: llamamos al metodo real del servicio
        List<MedianoDTO> result = serviceMediano.getMedianos();

        //ASSERT: comprobamos que lo que el metodo getMedianos devuelva sea lo que esperamos que devuelva

        //En este caso queremos que devuelva una lista con un solo elemento
        assertEquals(1, result.size());

        //hay que ver que los campos del MedianoDTO que devuelve sean iguales a lo que le entregamos de la entidad
        MedianoDTO dto = result.get(0);
        assertEquals("abuela", dto.nombre());
        assertEquals(139, dto.altura());
        assertEquals("abuela@gmail.com", dto.email());

        //Verificamos que el data access object solo haya sido llamado una vez
        verify(medianoDao, times(1)).findAll();
    }

    // ── TEST 2 ───────────────────────────────────────────────
    // WHAT: getMedianos() returns empty list when no data exists
    // WHY:  Without this test, a bug that returns null instead
    //       of empty list would cause NullPointerExceptions in
    //       the controller. Empty ≠ null. Always test this.
    // ─────────────────────────────────────────────────────────

    @Test
    void getMedianos_ShouldReturnAnEmptyList_WhenNoMedianosExist(){

        //ARRANGE: como la lsita va a estar vacia no hay que crear medianos
        when(medianoDao.findAll()).thenReturn(List.of());

        //ACT
        List<MedianoDTO> result = serviceMediano.getMedianos();

        //ASSERT: verificamos que la lista este vacia, no nula, vacia
        assertNotNull(result);
        assertTrue(result.isEmpty());

    }

    // ── TEST 3 ───────────────────────────────────────────────
    // WHAT: addMediano() saves successfully when name is new
    // WHY:  The happy path must work. This also verifies that
    //       the service correctly maps DTO fields to the entity
    //       before saving.
    // ─────────────────────────────────────────────────────────

    @Test
    void addMediano_shouldSaveMediano_whenNameIsNew(){

        //ARRANGE: creamos el mediano
        MedianoDTO mediano = new MedianoDTO("pepe", 115, "pepe@gmail.com");

        //comprobamos que en este momento el nombre pepe no este en la base de datos
        when(medianoDao.findMedianoByName(("pepe"))).thenReturn(Optional.empty());

        //simulamos el save
        Mediano saved = new Mediano();
        saved.setName("pepe");
        saved.setHeight(115);
        saved.setEmail("pepe@gmail.com");
        when(medianoDao.save(any(Mediano.class))).thenReturn(saved); //le decimos que cuando le pasen cualquier clase de mediano para guardar retorne lo que le acabamos de llenar al objeto saved

        //ACT
        Mediano result = serviceMediano.addMediano(mediano);

        //ASSERT
        //miramos que el objeto que se retorna cuando se carga tenga el nombre correcto
        assertEquals("pepe", result.getName());

        //verificamos que save() se llame solo una vez
        verify(medianoDao, times(1)).save(any(Mediano.class));

        //verificamos que el findByName de busqueda se halla realizado
        verify(medianoDao, times(1)).findMedianoByName("pepe");

    }

    // ── TEST 4 ───────────────────────────────────────────────
    // WHAT: addMediano() throws NameException when name exists
    // WHY:  This is the MOST IMPORTANT business rule in the app.
    //       If this breaks, duplicate medianos get created.
    //       This test protects that rule forever.
    // ─────────────────────────────────────────────────────────

    @Test
    void addMediano_ShouldThrowNameException_whenNameAlreadyExist(){

        //ARRANGE
        MedianoDTO dto = new MedianoDTO("pepito", 120, "pepitoperezgmail.com");

        //Simulamos que el nombre pepito ya existe en la base de datos
        Mediano existing = new Mediano();
        existing.setName("pepito");
        when(medianoDao.findMedianoByName("pepito")).thenReturn(Optional.of(existing));

        //ACT y ASSERT ponemos dentro del mismo assert el metodo de addMediano y comprobamos que la respuesta sea un name exception
        assertThrows(NameException.class, () -> serviceMediano.addMediano(dto));

        //despues de una excepcion es necesario verificar que el save() nunca se llame
        verify(medianoDao, never()).save(any());
    }

    // ── TEST 5 ───────────────────────────────────────────────
    // WHAT: getByName() returns the mediano when it exists
    // WHY:  The /filtrado/{nombre} endpoint depends on this.
    //       Verifies the delegation to the DAO works correctly.
    // ─────────────────────────────────────────────────────────

    @Test
    void getByName_ShouldReturnEmpty_whenNameDoesNotExist(){
        //ARRANGE
        when(medianoDao.findMedianoByName("Nobody")).thenReturn(Optional.empty());

        //ACT
        Optional<Mediano> result = serviceMediano.getByName("Nobody");

        //ASSERT
        assertFalse(result.isPresent());
    }

}
