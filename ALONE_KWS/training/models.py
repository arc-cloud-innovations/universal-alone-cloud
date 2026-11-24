import torch
import torch.nn as nn

class SmallCNNKWS(nn.Module):
    """
    Standard small 2D CNN baseline for Keyword Spotting.
    Input: (B, 1, 100, 40)
    Output: (B, 3) -> [ALONE, UNKNOWN, BACKGROUND]
    """
    def __init__(self, num_classes=3):
        super().__init__()
        self.conv1 = nn.Conv2d(1, 28, kernel_size=(10, 4), stride=(2, 1), padding=(5, 2))
        self.bn1 = nn.BatchNorm2d(28)
        self.relu1 = nn.ReLU()
        self.pool1 = nn.MaxPool2d(kernel_size=(2, 2))

        self.conv2 = nn.Conv2d(28, 32, kernel_size=(5, 3), stride=(1, 1), padding=(2, 1))
        self.bn2 = nn.BatchNorm2d(32)
        self.relu2 = nn.ReLU()
        self.pool2 = nn.MaxPool2d(kernel_size=(2, 2))

        self.dropout = nn.Dropout(0.3)
        self.fc = nn.Linear(3840, num_classes)

    def forward(self, x):
        # x: (B, 1, 100, 40)
        x = self.pool1(self.relu1(self.bn1(self.conv1(x))))
        x = self.pool2(self.relu2(self.bn2(self.conv2(x))))
        x = self.dropout(x)
        x = torch.flatten(x, 1)
        x = self.fc(x)
        return x


class DSCNNBlock(nn.Module):
    """
    Depthwise Separable Convolution block.
    """
    def __init__(self, in_channels, out_channels, stride=(1, 1)):
        super().__init__()
        # Depthwise
        self.depthwise = nn.Conv2d(
            in_channels, in_channels, kernel_size=(3, 3),
            stride=stride, padding=1, groups=in_channels, bias=False
        )
        self.bn_dw = nn.BatchNorm2d(in_channels)
        self.relu_dw = nn.ReLU()

        # Pointwise
        self.pointwise = nn.Conv2d(
            in_channels, out_channels, kernel_size=1, bias=False
        )
        self.bn_pw = nn.BatchNorm2d(out_channels)
        self.relu_pw = nn.ReLU()

    def forward(self, x):
        x = self.relu_dw(self.bn_dw(self.depthwise(x)))
        x = self.relu_pw(self.bn_pw(self.pointwise(x)))
        return x


class DSCNNKWS(nn.Module):
    """
    Depthwise Separable CNN (DS-CNN) for low-power edge Keyword Spotting.
    Significantly fewer parameters and compute than Standard CNN.
    Input: (B, 1, 100, 40)
    Output: (B, 3) -> [ALONE, UNKNOWN, BACKGROUND]
    """
    def __init__(self, num_classes=3):
        super().__init__()
        # Initial standard convolution
        self.stem = nn.Sequential(
            nn.Conv2d(1, 48, kernel_size=(5, 4), stride=(2, 2), padding=(2, 2), bias=False),
            nn.BatchNorm2d(48),
            nn.ReLU()
        )

        # 4 DS-CNN blocks
        self.block1 = DSCNNBlock(48, 48)
        self.block2 = DSCNNBlock(48, 48)
        self.block3 = DSCNNBlock(48, 48)
        self.block4 = DSCNNBlock(48, 48)

        # Global average pooling
        self.avg_pool = nn.AdaptiveAvgPool2d((1, 1))
        self.dropout = nn.Dropout(0.3)
        self.classifier = nn.Linear(48, num_classes)

    def forward(self, x):
        # x: (B, 1, 100, 40)
        x = self.stem(x)
        x = self.block1(x)
        x = self.block2(x)
        x = self.block3(x)
        x = self.block4(x)
        x = self.avg_pool(x)
        x = self.dropout(x)
        x = torch.flatten(x, 1)
        x = self.classifier(x)
        return x

if __name__ == "__main__":
    dummy_input = torch.randn(1, 1, 100, 40)
    cnn = SmallCNNKWS()
    dscnn = DSCNNKWS()
    
    cnn_out = cnn(dummy_input)
    dscnn_out = dscnn(dummy_input)
    
    cnn_params = sum(p.numel() for p in cnn.parameters() if p.requires_grad)
    dscnn_params = sum(p.numel() for p in dscnn.parameters() if p.requires_grad)
    
    print(f"Small CNN Output shape: {cnn_out.shape}, Total Trainable Params: {cnn_params}")
    print(f"DS-CNN Output shape: {dscnn_out.shape}, Total Trainable Params: {dscnn_params}")
