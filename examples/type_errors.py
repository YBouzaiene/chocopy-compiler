class Counter(object):
    count: int = 0

    def add(self: "Counter", amount: int) -> int:
        self.count = self.count + amount
        return self.count

counter: Counter = None
total: int = 0
name: str = "total"

counter = Counter()
total = counter.add("one")
total = name + 1
counter.reset()
if total:
    print(name[True])
