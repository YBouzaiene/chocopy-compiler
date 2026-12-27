class Greeter(object):
    greeting: str = "Hello, "

    def greet(self: "Greeter", name: str) -> str:
        return self.greeting + name

def factorial(n: int) -> int:
    if n <= 1:
        return 1
    return n * factorial(n - 1)

name: str = ""
greeter: Greeter = None

greeter = Greeter()
for name in ["Ada", "Alan"]:
    print(greeter.greet(name))
print(factorial(5))
