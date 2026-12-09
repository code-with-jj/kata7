package kata5;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FibonacciTest {
    @Test
    void returnsEmptySequenceForZeroTerms() {
        assertArrayEquals(new int[0], Fibonacci.sequence(0));
    }

    @Test
    void computesSequenceInOrder() {
        assertArrayEquals(new int[]{0, 1, 1, 2, 3, 5, 8, 13, 21, 34}, Fibonacci.sequence(10));
    }
}
