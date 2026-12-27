# A small tour of the language.
class Shape(object):
    name: str = "shape"

    def area(self: "Shape") -> int:
        return 0

    def describe(self: "Shape") -> object:
        print(self.name)
        print(self.area())

class Square(Shape):
    side: int = 1

    def area(self: "Square") -> int:
        return self.side * self.side

def make_square(side: int) -> Square:
    square: Square = None
    square = Square()
    square.name = "square"
    square.side = side
    return square

def total(shapes: [Shape]) -> int:
    result: int = 0
    shape: Shape = None
    for shape in shapes:
        result = result + shape.area()
    return result

shapes: [Shape] = None
i: int = 1

shapes = [Shape()]
while i <= 3:
    shapes = shapes + [make_square(i)]
    i = i + 1

if total(shapes) > 10 and len(shapes) == 4:
    print("big")
elif total(shapes) == 0:
    print("empty")
else:
    print("small")
