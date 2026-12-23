"""Stand-in for paho-mqtt (web demo only): the demo calls the rule engine directly, without a broker."""


class CallbackAPIVersion:
    VERSION2 = 2


class Client:
    def __init__(self, *args, **kwargs):
        raise RuntimeError("MQTT is not available in the web demo")